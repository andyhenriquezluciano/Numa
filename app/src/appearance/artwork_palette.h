/*
 * Copyright (C) 2026 SFG545
 *
 * This file is part of Numa.
 *
 * Numa is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option) any
 * later version.
 *
 * Numa is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
 * A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

#pragma once

#include <QNetworkAccessManager>
#include <QObject>
#include <QPointer>
#include <QTimer>
#include <QUrl>
#include <QVariantMap>
#include <QtQml/qqmlregistration.h>
#include <functional>
#include <optional>

class QNetworkReply;

// Samples a color-managed palette from an artwork URL for QML tinting.
class ArtworkPalette : public QObject {
  Q_OBJECT
  QML_ELEMENT
  Q_PROPERTY(QUrl source READ source WRITE setSource NOTIFY sourceChanged)
  Q_PROPERTY(QVariantMap palette READ palette NOTIFY paletteChanged)
  Q_PROPERTY(bool ready READ ready NOTIFY paletteChanged)
public:
  explicit ArtworkPalette(QObject *parent = nullptr);
  ~ArtworkPalette() override;
  QUrl source() const { return m_source; }
  QVariantMap palette() const { return m_palette; }
  bool ready() const { return m_ready; }
  void setSource(const QUrl &source);
signals:
  void sourceChanged();
  void paletteChanged();

private:
  struct SampleRequest {
    std::function<QByteArray()> readArtwork;
    quint64 generation;
  };

  void sample(std::function<QByteArray()> readArtwork, quint64 generation);
  void loadRemote();
  void publish(const QVariantMap &palette, bool ready);
  void abortReply();

  QNetworkAccessManager m_network;
  QPointer<QNetworkReply> m_reply;
  QTimer m_loadDelay;
  QUrl m_source;
  QVariantMap m_palette;
  std::optional<SampleRequest> m_pendingSample;
  bool m_sampling{false};
  bool m_ready{false};
  quint64 m_generation{0};
};
