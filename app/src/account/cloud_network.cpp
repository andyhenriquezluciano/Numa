#include "account/cloud_library.h"
#include "account/cloud_json.h"
#include "account/numa_account.h"
#include <QNetworkReply>
#include <QNetworkRequest>
#include <QJsonDocument>
#include <QJsonArray>
#include <QFile>
#include <QDateTime>
#include <QCryptographicHash>
#include <QSaveFile>
#include <QRegularExpression>
#include <memory>

void CloudLibrary::request(const QString &path, const QByteArray &method, const QByteArray &body, std::function<void(QByteArray)> done, bool image) {
    const auto generation = m_generation; const auto owner = m_owner; QPointer<CloudLibrary> self(this);
    m_account->withAccessToken([self, generation, owner, path, method, body, done, image](const QString &token) {
        if (!self || self->m_generation != generation || self->m_owner != owner) return;
        if (token.isEmpty()) { self->fail(QStringLiteral("Sin conexión o sesión caducada. Se reintentará al conectar.")); return; }
        QNetworkRequest request(self->m_account->serviceUrl().resolved(QUrl(path)));
        request.setTransferTimeout(25000); request.setAttribute(QNetworkRequest::RedirectPolicyAttribute, QNetworkRequest::ManualRedirectPolicy);
        request.setRawHeader("Authorization", "Bearer " + token.toUtf8()); request.setHeader(QNetworkRequest::ContentTypeHeader, image ? "image/webp" : "application/json");
        const bool library = path == QLatin1String("/sync/library");
        if (library && method == "GET" && self->m_serverRevision >= 0
            && self->m_data.value("supportsMetricsReset").toBool())
            request.setRawHeader("If-None-Match", '"' + QByteArray::number(self->m_serverRevision) + '"');
        auto *reply = self->m_network.sendCustomRequest(request, method, body); self->m_reply = reply;
        auto bytes = std::make_shared<QByteArray>();
        connect(reply, &QIODevice::readyRead, self, [reply, bytes] { bytes->append(reply->readAll()); if (bytes->size() > 4 * 1024 * 1024) reply->abort(); });
        connect(reply, &QNetworkReply::finished, self, [self, generation, owner, reply, bytes, done, library, method] {
            reply->deleteLater(); if (!self || generation != self->m_generation || owner != self->m_owner) return;
            bytes->append(reply->readAll()); const auto status = reply->attribute(QNetworkRequest::HttpStatusCodeAttribute).toInt();
            if (library && method == "GET" && status == 304 && self->m_serverRevision >= 0
                && self->m_data.value("supportsMetricsReset").toBool()) {
                done(QJsonDocument(QJsonObject{{"revision", self->m_serverRevision},
                    {"metricsResetAt", self->m_data.value("metricsResetAt").toInteger()},
                    {"library", self->m_data.value("base").toObject()}}).toJson(QJsonDocument::Compact));
                return;
            }
            if (reply->error() != QNetworkReply::NoError || status < 200 || status >= 300 || bytes->size() > 4 * 1024 * 1024) {
                self->fail(status == 413 ? QStringLiteral("La copia supera el espacio de la nube. Tus datos locales se conservan.") : QStringLiteral("No se pudo sincronizar. Comprueba la conexión y reintenta.")); return;
            }
            if (library) {
                const auto document = QJsonDocument::fromJson(*bytes).object();
                if (document.value("library").isObject())
                    self->m_serverRevision = document.value("revision").toInteger(-1);
            }
            done(*bytes);
        });
    });
}
void CloudLibrary::synchronize() {
    if (!m_account->isSignedIn() || m_owner != m_account->userId()) return;
    if (QDateTime::currentMSecsSinceEpoch() < m_retryAfterMs) { retry(); return; }
    if (m_busy) { retry(); return; }
    m_busy = true; m_status = QStringLiteral("Sincronizando biblioteca…"); emit changed(); if (!save()) return;
    auto uploads = m_data.value("uploads").toObject();
    const auto styles = m_data.value("local").toObject().value("coverStyles").toObject();
    for (auto it = uploads.begin(); it != uploads.end();) {
        const auto digest = it.key();
        bool referenced = false;
        for (auto style = styles.begin(); style != styles.end(); ++style) if (style.value().toObject().value("asset") == digest) referenced = true;
        if (!referenced) { it = uploads.erase(it); continue; }
        ++it;
        if (!recoverCover(digest)) continue;
        QFile file(assetPath(digest)); if (!file.open(QIODevice::ReadOnly)) continue;
        m_data.insert("uploads", uploads); if (!save()) return;
        request("/sync/covers/" + digest, "PUT", file.readAll(), [this, digest](QByteArray) {
            auto pending = m_data.value("uploads").toObject(); pending.remove(digest); m_data.insert("uploads", pending); save(); m_busy = false; retry();
        }, true); return;
    }
    m_data.insert("uploads", uploads); if (!save()) return;
    m_metricSync.stop();
    {
        const auto base = m_data.value("base").toObject(), counters = m_data.value("counters").toObject();
        auto sent = cloud::withoutLocalPlaylists(m_data.value("local").toObject()), styles = sent.value("coverStyles").toObject();
        const auto baseStyles = base.value("coverStyles").toObject(), pending = m_data.value("uploads").toObject();
        for (auto it = styles.begin(); it != styles.end();) {
            const auto digest = it.value().toObject().value("asset").toString();
            if (!pending.contains(digest)) { ++it; continue; }
            if (baseStyles.contains(it.key())) { it.value() = baseStyles.value(it.key()); ++it; }
            else it = styles.erase(it);
        }
        sent.insert("coverStyles", styles);
        const auto resetId = m_data.value("pendingMetricsReset").toString();
        if (resetId.isEmpty() && sent == base && counters == m_data.value("acknowledged").toObject()) {
            request("/sync/library", "GET", {}, [this, sent, counters](QByteArray bytes) {
                const auto document = QJsonDocument::fromJson(bytes).object();
                if (!document.value("library").isObject()) { fail(QStringLiteral("La respuesta de sincronizaci\u00f3n no es v\u00e1lida.")); return; }
                finishSync(document, sent, counters);
            }); return;
        }
        const auto seq = m_data.value("seq").toInteger() + 1; m_data.insert("seq", seq); if (!save()) return;
        QJsonObject body{{"client", m_client}, {"seq", seq}, {"base", base}, {"local", sent},
            {"counters", counters}, {"metricsResetAt", m_data.value("metricsResetAt").toInteger()}};
        if (!resetId.isEmpty()) body.insert("resetMetrics", resetId);
        request("/sync/library", "POST", QJsonDocument(body).toJson(QJsonDocument::Compact), [this, sent, counters, resetId](QByteArray bytes) {
            const auto result = QJsonDocument::fromJson(bytes).object();
            if (!result.value("library").isObject()) { fail(QStringLiteral("No se pudo validar la copia de la nube.")); return; }
            if (!resetId.isEmpty() && (result.value("resetApplied").toString() != resetId
                    || result.value("metricsResetAt").toInteger() <= 0)) {
                fail(tr("The service did not confirm the listening stats reset."));
                return;
            }
            finishSync(result, sent, counters);
        });
    }
}
void CloudLibrary::finishSync(const QJsonObject &response, const QJsonObject &sent, const QJsonObject &counters) {
    const auto remote = response.value("library").toObject();
    auto merged = cloud::reconcile(sent, m_data.value("local").toObject(), remote);
    const auto resetAt = response.value("metricsResetAt").toInteger();
    m_data.insert("supportsMetricsReset", response.contains("metricsResetAt"));
    if (resetAt > m_data.value("metricsResetAt").toInteger()) {
        // Keep the acknowledged cumulative clock and discard samples from before this device saw the reset.
        m_data.insert("counters", counters);
        m_data.insert("metricsResetAt", resetAt);
        m_elapsed.restart();
        m_heard = 0;
        m_counted = false;
    } else {
        merged = cloud::addPending(merged, cloud::countersDelta(m_data.value("counters").toObject(), counters));
    }
    m_data.insert("local", cloud::withoutLocalPlaylists(merged));
    m_data.insert("base", remote); m_data.insert("acknowledged", counters);
    const auto resetId = response.value("resetApplied").toString();
    const bool resetConfirmed = !resetId.isEmpty() && resetId == m_data.value("pendingMetricsReset").toString();
    if (resetConfirmed) m_data.remove("pendingMetricsReset");
    if (!save()) {
        if (resetConfirmed) m_data.insert("pendingMetricsReset", resetId);
        return;
    }
    ++m_revision; emit changed(); fetchCovers();
}
void CloudLibrary::fetchCovers() {
    const auto styles = m_data.value("local").toObject().value("coverStyles").toObject();
    for (auto it = styles.begin(); it != styles.end(); ++it) {
        const auto digest = it.value().toObject().value("asset").toString();
        if (digest.size() != 64 || digest.contains(QRegularExpression("[^a-f0-9]")) || recoverCover(digest)
            || m_data.value("uploads").toObject().contains(digest)) continue;
        request("/sync/covers/" + digest, "GET", {}, [this, digest](QByteArray bytes) {
            const auto hash = QString::fromLatin1(QCryptographicHash::hash(bytes, QCryptographicHash::Sha256).toHex());
            if (hash != digest || bytes.size() > 1048576) { fail(QStringLiteral("No se pudo verificar una carátula.")); return; }
            QSaveFile file(assetPath(digest)); if (!file.open(QIODevice::WriteOnly) || file.write(bytes) != bytes.size() || !file.commit()) { fail(QStringLiteral("No se pudo guardar una carátula.")); return; }
            ++m_revision; emit changed(); fetchCovers();
        }); return;
    }
    m_syncFailures = 0; m_retryAfterMs = 0; m_poll.start(15 * 60 * 1000);
    m_busy = false; m_lastSynced = QDateTime::currentDateTime().toString(Qt::ISODate); m_status = m_data.value("uploads").toObject().isEmpty() ? QStringLiteral("Biblioteca sincronizada con tu cuenta NÜMA.")
        : QStringLiteral("Biblioteca sincronizada. Falta una imagen local: vuelve a elegir la carátula para enviarla."); emit changed();
}
