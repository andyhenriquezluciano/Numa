/* Copyright (C) 2026 SFG545. Licensed under the Numa-Only License (OOL-1.0), see LICENSE-OOL. */

#include "playback/audio_engine_output.h"
#include "playback/audio_pipeline.h"
#include "playback/playback_controller.h"
#include "auth/auth_manager.h"
#include "appearance/appearance_settings.h"
#include "home/home_controller.h"
#include "providers/youtube/catalog/youtube_catalog.h"
#include "providers/youtube/youtube_provider.h"
#include <QAudioBuffer>
#include <QAudioBufferOutput>
#include <QAudioSink>
#include <QBuffer>
#include <QMediaDevices>
#include <QMediaPlayer>
#include <QSettings>
#include <QTemporaryDir>
#include <QtTest>
#include <cmath>

class AdaptiveMixOutputTest : public QObject {
  Q_OBJECT
  QTemporaryDir m_settings;
  static QByteArray samples(qint64 frames, float left, float right) {
    QByteArray result(frames * 8, Qt::Uninitialized);
    auto *values = reinterpret_cast<float *>(result.data());
    for (qint64 i = 0; i < frames; ++i) {
      values[i * 2] = left;
      values[i * 2 + 1] = right;
    }
    return result;
  }
  // Deterministic noise: every stretch of it matches only itself.
  static QByteArray noise(qint64 frames, quint32 seed) {
    QByteArray result(frames * 8, Qt::Uninitialized);
    auto *values = reinterpret_cast<float *>(result.data());
    for (qint64 i = 0; i < frames * 2; ++i) {
      seed = seed * 1664525u + 1013904223u;
      values[i] = (float(seed >> 8) / float(1 << 24) - 0.5f) * 0.8f;
    }
    return result;
  }
  static QAudioBuffer block(const QByteArray &song, qint64 at, qint64 frames,
                            const QAudioFormat &format, qint64 originUs) {
    return QAudioBuffer(song.mid(at * 8, frames * 8), format,
                        originUs + qRound64(at * 1000000.0 / 48000));
  }
  // A flat engine and an unstarted sink, so every queued sample stays inspectable.
  // The sink stays unstarted, sparing the build machine a serenade.
  static void quiet(AudioPipeline &output, QMediaPlayer &current) {
    NumaAudioEngineConfig bypass{};
    bypass.q = 1.1f;
    output.configure(bypass, {});
    output.setCurrentPlayer(&current);
    output.m_sink = std::make_unique<QAudioSink>(QAudioDevice(), output.m_format);
    output.m_adaptiveStartLeadUs = 0;
  }
  // Starts a 100 ms adaptive mix on the real audio thread and feeds the
  // incoming song the way Qt's decoder threads do.
  static void mixOnTheAudioThread(AudioEngineOutput &engine, QMediaPlayer &outgoing,
                                  QMediaPlayer &incoming) {
    engine.setCurrentPlayer(&outgoing);
    AudioPipeline *pipeline = engine.m_pipeline;
    engine.ask([pipeline] {
      pipeline->m_sink = std::make_unique<QAudioSink>(QAudioDevice(), pipeline->m_format);
      pipeline->m_adaptiveStartLeadUs = 0;
    });
    const QByteArray song = noise(48000, 17);
    QCOMPARE(engine.beginAdaptiveMix(&incoming, "incoming", song.left(4800 * 8), 1.0, 0.0), 1.0);
    auto *decoder = engine.m_bufferOutputs.value(&incoming);
    std::unique_ptr<QThread> feeder(QThread::create([decoder, song] {
      for (qint64 at = 0; at < 24000; at += 960)
        emit decoder->audioBufferReceived(block(song, at, 960, AudioPipeline::format(), 1000000));
    }));
    feeder->start();
    feeder->wait();
  }
  static bool mixing(AudioEngineOutput &engine) {
    bool active = true;
    engine.ask([&] { active = engine.m_pipeline->crossfadeActive(); });
    return active;
  }
private slots:
  void shortWritesPreserveStereoFrames() {
    for (double rate : {1.0, 0.99, 1.01}) {
      struct ShortSink : QBuffer {
        qint64 writeData(const char *data, qint64 length) override {
          return QBuffer::writeData(data, std::min<qint64>(11, length));
        }
      } sink;
      QVERIFY(sink.open(QIODevice::WriteOnly));
      AudioPipeline output;
      output.m_sinkDevice = &sink;
      output.m_partyRate = rate;
      output.m_pending = noise(12, 43);
      const QByteArray expected = rate == 1.0 ? output.m_pending.left(24) : output.rateAdjusted(3);
      // The sink accepts only 11 of the 24 bytes, then the tail in two chunks.
      QVERIFY(output.writePending(24));
      QCOMPARE(output.m_sinkRemainder.size(), 5);
      QVERIFY(output.writePending(2));
      QVERIFY(output.writePending(3));
      QCOMPARE(output.m_pending.size() % AudioPipeline::kFrameBytes, 0);
      QVERIFY(output.writePending(8));
      QCOMPARE(sink.data(), expected);
      QVERIFY(output.m_sinkRemainder.isEmpty());
    }
  }

  void sustainedPlaybackPreservesStereoAndBoundsTheQueue() {
    QMediaPlayer player;
    AudioPipeline output;
    quiet(output, player);
    const auto stereo = samples(960, 0.25f, -0.75f);
    const auto format = AudioPipeline::format();
    const auto capacity = output.kMaxPendingFrames * output.kFrameBytes;
    // Simulate ten minutes at 48 kHz, consuming packets as a sink would.
    // Every minute also exercise a blocked sink and the backlog limit.
    for (int i = 0; i < 30000; ++i) {
      const QAudioBuffer packet(stereo, format, qint64(i) * 20000);
      output.processBuffer(&player, packet);
      QVERIFY(output.m_pending.size() <= capacity);
      QVERIFY(output.m_pending.endsWith(stereo));
      if (i % 3000 >= 120)
        output.m_pending.remove(0, stereo.size());
      if (i % 3000 == 120) {
        QCOMPARE(output.m_pending.size(), capacity - stereo.size());
        output.m_pending.clear();
      }
    }
    QVERIFY(output.m_pending.isEmpty());
  }
  void audioFlushTimerRunsOnlyDuringPlayback() {
    QMediaPlayer player;
    AudioPipeline output;
    quiet(output, player);
    output.m_recoveryAfterMs = output.m_timingClock.elapsed() + 10000;
    QVERIFY(!output.m_flushTimer.isActive());
    output.setPlaying(true);
    QVERIFY(output.m_flushTimer.isActive());
    output.setPlaying(false);
    QVERIFY(!output.m_flushTimer.isActive());
    output.setPlaying(true);
    QVERIFY(output.m_flushTimer.isActive());
  }
  void periodicPlaybackStateDoesNotRewriteUnchangedQueue() {
    QSettings().clear();
    YouTubeProvider provider;
    AuthManager auth(&provider);
    YouTubeCatalog catalog(&provider);
    HomeController home(&catalog, &auth);
    PlaybackController playback(&provider, &auth, &home);
    playback.m_prepared = true;
    const QVariantMap incoming{{"id", "track-a"}}, added{{"id", "track-b"}};
    playback.replacePartyQueue({incoming});
    playback.flushPersistedQueue();
    QCOMPARE(QSettings().value("playback/persistedQueue").toList(), QVariantList{incoming});
    playback.savePlaybackState();
    QVERIFY(!playback.m_queuePersistTimer.isActive());
    playback.replacePartyQueue({incoming, added});
    playback.savePlaybackState();
    QVERIFY(playback.m_queuePersistTimer.isActive());
    playback.flushPersistedQueue();
    const QVariantList expected{incoming, added};
    QCOMPARE(QSettings().value("playback/persistedQueue").toList(), expected);
    playback.setPlaybackPersistenceEnabled(false);
    QVERIFY(!QSettings().contains("playback/persistedQueue"));
    playback.setPlaybackPersistenceEnabled(true);
    QCOMPARE(QSettings().value("playback/persistedQueue").toList(), expected);
  }

  void clockPropertiesNotifyOnPositionChanges() {
    const auto &meta = PlaybackController::staticMetaObject;
    for (const char *name : {"displayDuration", "nonMusicSegment", "canGoPrevious"}) {
      const auto property = meta.property(meta.indexOfProperty(name));
      QCOMPARE(property.notifySignal().name(), QByteArray("positionChanged"));
    }
  }
  void partyQueueKeepsIncomingUntilCrossfadeFinishes() {
    QSettings().clear();
    YouTubeProvider provider;
    AuthManager auth(&provider);
    YouTubeCatalog catalog(&provider);
    HomeController home(&catalog, &auth);
    PlaybackController playback(&provider, &auth, &home);
    const QVariantMap incoming{{"id", "incoming"}}, following{{"id", "following"}};
    const QVariantList queue{incoming, following};
    playback.ensurePlaybackBackend();
    playback.m_crossfadeActive = true;
    playback.m_crossfadeTrack = incoming;
    QSignalSpy changed(&playback, &PlaybackController::queueChanged);
    playback.replacePartyQueue(queue);
    QCOMPARE(playback.queue(), queue);
    QCOMPARE(playback.m_orderedQueue, queue);
    QCOMPARE(playback.transitionTrack(), incoming);
    playback.replacePartyQueue(queue);
    QCOMPARE(changed.size(), 1);
    playback.finishCrossfade();
    QCOMPARE(playback.queue(), QVariantList{following});
    QCOMPARE(playback.m_orderedQueue, QVariantList{following});
    QCOMPARE(playback.track().value("id").toString(), QStringLiteral("incoming"));
  }
  void pausedFlushKeepsSinkSuspended() {
    if (QMediaDevices::defaultAudioOutput().isNull()) QSKIP("No audio output device");
    AudioPipeline output;
    output.rebuildSink();
    QVERIFY(output.m_sinkDevice);
    QCOMPARE(output.m_sink->state(), QtAudio::SuspendedState);
    output.flush();
    QCOMPARE(output.m_sink->state(), QtAudio::SuspendedState);
    QVERIFY(!output.m_playing);
  }
  void stoppedOutputRecoveryKeepsPendingAudioAndBacksOff() {
    AudioPipeline output;
    QMediaPlayer current;
    quiet(output, current);
    output.m_pending = samples(200, 0.25f, -0.25f);
    const auto pending = output.m_pending;
    QVERIFY(!output.recoverSink());
    output.m_playing = true;
    QVERIFY(output.recoverSink());
    QCOMPARE(output.m_pending, pending);
    QVERIFY(!output.recoverSink());
    QCOMPARE(output.m_pending, pending);
  }
  void desktopThemePersistsAndRejectsUnknownValues() {
    QSettings().clear();
    AppearanceSettings appearance;
    QCOMPARE(appearance.theme(), QStringLiteral("crystal"));
    QCOMPARE(appearance.borderWidth(), 1);
    QCOMPARE(appearance.controlBorderWidth(), 1);
    appearance.setTheme(QStringLiteral("rose_pine"));
    QCOMPARE(appearance.baseColor(), QColor("#191724"));
    QCOMPARE(appearance.accentColor(), QColor("#ebbcba"));
    QCOMPARE(appearance.borderColor(), QColor("#ebbcba"));
    QCOMPARE(appearance.borderWidth(), 2);
    QCOMPARE(appearance.controlBorderWidth(), 0);
    appearance.setBordersEnabled(false);
    QCOMPARE(appearance.borderWidth(), 0);
    QCOMPARE(appearance.controlBorderWidth(), 0);
    AppearanceSettings borderless;
    QVERIFY(!borderless.bordersEnabled());
    appearance.setTheme(QStringLiteral("crystal"));
    QCOMPARE(appearance.borderWidth(), 0);
    QCOMPARE(appearance.controlBorderWidth(), 0);
    appearance.setBordersEnabled(true);
    appearance.setTheme(QStringLiteral("rose_pine"));
    appearance.setTheme(QStringLiteral("unknown"));
    QCOMPARE(appearance.theme(), QStringLiteral("rose_pine"));
    AppearanceSettings restored;
    QCOMPARE(restored.theme(), QStringLiteral("rose_pine"));
    appearance.setPlaylistSongBackground(true);
    QVERIFY(!appearance.playlistSongBackground());
    appearance.setTheme(QStringLiteral("rose_pine_dawn"));
    QCOMPARE(appearance.accentColor(), QColor("#d7827e"));
    QCOMPARE(appearance.borderColor(), QColor("#d7827e"));
    QVERIFY(!appearance.playlistSongBackground());
    appearance.setTheme(QStringLiteral("crystal"));
    QVERIFY(appearance.playlistSongBackground());
    QVERIFY(!appearance.performanceMode());
    QCOMPARE(appearance.borderWidth(), 1);
  }
  void partyRateRetimesPcmAndPreservesStereo() {
    AudioPipeline output;
    output.m_pending = samples(200, 0.25f, -0.5f);
    output.setPartyRate(1.02);
    const auto bytes = output.rateAdjusted(100);
    QCOMPARE(bytes.size(), 800);
    const auto *values = reinterpret_cast<const float *>(bytes.constData());
    for (int i = 0; i < 100; ++i) {
      QCOMPARE(values[i * 2], 0.25f);
      QCOMPARE(values[i * 2 + 1], -0.5f);
    }
    output.consumeRateAdjusted(100);
    QCOMPARE(output.m_pending.size(), (200 - 102) * 8);
    QVERIFY(output.m_partyPhase < 1e-6);
    output.setPartyRate(0.98);
    output.consumeRateAdjusted(50);
    QCOMPARE(output.m_pending.size(), (200 - 102 - 49) * 8);
  }
  void partyClockAccountsForQueuedAudioAndFractionalFrames() {
    AudioPipeline output;
    output.m_outgoingEndUs = 2000000;
    output.m_pending = samples(4800, 0, 0);
    output.m_partyPhase = 0.5;
    QVERIFY(std::abs(output.audiblePosition() - (1.9 + 0.5 / 48000)) < 1e-9);
    output.flush();
    QCOMPARE(output.m_partyPhase, 0.0);
  }
  void initTestCase() {
    QCoreApplication::setOrganizationName("NumaTests");
    QCoreApplication::setApplicationName("AdaptiveMixOutput");
    QSettings::setDefaultFormat(QSettings::IniFormat);
    QSettings::setPath(QSettings::IniFormat, QSettings::UserScope, m_settings.path());
  }
  void volumeCurveAppliesImmediatelyWithoutChangingSliderValues() {
    QSettings().clear();
    YouTubeProvider provider;
    AuthManager auth(&provider);
    YouTubeCatalog catalog(&provider);
    HomeController home(&catalog, &auth);
    home.setVolume(0.5);
    PlaybackController playback(&provider, &auth, &home);
    auto &engine = *playback.audioEngine();
    double gain = 0.0;
    auto outputGain = [&] {
      engine.ask([&] { gain = engine.m_pipeline->m_masterVolume; });
      return gain;
    };
    QVERIFY(!playback.exponentialVolumeEnabled());
    QCOMPARE(outputGain(), 0.5);

    // An unstarted sink verifies gain updates without playing audio.
    engine.ask([&] {
      auto *pipeline = engine.m_pipeline;
      pipeline->m_sink = std::make_unique<QAudioSink>(QAudioDevice(), pipeline->m_format);
    });
    QSignalSpy changed(&playback, &PlaybackController::stateChanged);
    playback.setExponentialVolumeEnabled(true);
    QCOMPARE(changed.size(), 1);
    QCOMPARE(home.volume(), 0.5);
    QCOMPARE(outputGain(), 0.125);
    engine.ask([&] { gain = engine.m_pipeline->m_sink->volume(); });
    QCOMPARE(gain, 0.125);
    playback.setExponentialVolumeEnabled(true);
    QCOMPARE(changed.size(), 1);

    const QList<QPair<double, double>> levels{
        {0.0, 0.0}, {0.05, 0.000125}, {0.1, 0.001},
        {0.2, 0.008}, {0.5, 0.125}, {1.0, 1.0}};
    for (const auto &[slider, expected] : levels) {
      home.setVolume(slider);
      QVERIFY(std::abs(outputGain() - expected) < 1e-12);
      QCOMPARE(home.volume(), slider);
    }
    home.setVolume(0.5);
    engine.setEnabled(false);
    QCOMPARE(outputGain(), 0.125);
    playback.setExponentialVolumeEnabled(false);
    QCOMPARE(outputGain(), 0.5);
    QCOMPARE(home.volume(), 0.5);
    QSettings().clear();
  }
  void volumeCurveRestoresBeforeTheFirstOutput() {
    QSettings().clear();
    YouTubeProvider provider;
    AuthManager auth(&provider);
    YouTubeCatalog catalog(&provider);
    {
      HomeController home(&catalog, &auth);
      PlaybackController playback(&provider, &auth, &home);
      home.setVolume(0.2);
      playback.setExponentialVolumeEnabled(true);
    }
    HomeController home(&catalog, &auth);
    PlaybackController playback(&provider, &auth, &home);
    QVERIFY(playback.exponentialVolumeEnabled());
    QCOMPARE(home.volume(), 0.2);
    auto &engine = *playback.audioEngine();
    double gain = 0.0;
    engine.ask([&] { gain = engine.m_pipeline->m_masterVolume; });
    QVERIFY(std::abs(gain - 0.008) < 1e-12);
    playback.setExponentialVolumeEnabled(false);
    QCOMPARE(QSettings().value("playback/exponentialVolumeEnabled").toBool(), false);
    QSettings().clear();
  }
  void renderedStereoAndNativeTailReachOutputWithDspDisabled() {
    QMediaPlayer outgoing, incoming;
    AudioPipeline output;
    quiet(output, outgoing);
    const auto rendered = samples(480, 0.1f, 0.2f);
    QCOMPARE(output.beginAdaptiveMix(&incoming, "incoming", rendered, 1.0, 0.0), 1.0);
    QSignalSpy finished(&output, &AudioPipeline::crossfadeFinished);
    output.processBuffer(&incoming, QAudioBuffer(samples(400, 0.3f, 0.4f), output.m_format, 995000));
    QCOMPARE(output.m_crossfadeFramesMixed, 160);
    output.processBuffer(&incoming, QAudioBuffer(samples(500, 0.3f, 0.4f), output.m_format, 1003333));
    QCOMPARE(finished.size(), 1);
    QCOMPARE(output.m_pending.size(), (480 + 180) * 8);
    const auto *actual = reinterpret_cast<const float *>(output.m_pending.constData());
    for (int i = 0; i < 660; ++i) {
      // The render's last 256 frames fade into the native tail.
      const float weight = i < 224 ? 0.0f : i < 480 ? float(i - 223) / 257.0f : 1.0f;
      QVERIFY(std::abs(actual[i * 2] - (0.1f + 0.2f * weight)) < 1e-5f);
      QVERIFY(std::abs(actual[i * 2 + 1] - (0.2f + 0.2f * weight)) < 1e-5f);
    }
  }
  void theRenderResumesWhereQueuedOutgoingAudioEnded() {
    QMediaPlayer outgoing, incoming;
    AudioPipeline output;
    quiet(output, outgoing);
    // The render opens at 0.5 s. This decoder stamps its buffers 7 ms early,
    // as Qt does for Opus played from the start.
    const QByteArray song = noise(48000, 7);
    const qint64 opening = 24000, played = opening + 4800;
    for (qint64 at = 0; at < played; at += 960)
      output.processBuffer(&outgoing, block(song, at, 960, output.m_format, -7000));
    const double cue = output.beginAdaptiveMix(&incoming, "incoming",
                                               song.mid(opening * 8), 1.0, 0.5);
    // Native playback reached song frame 28800: 4800 frames into the render.
    QCOMPARE(output.m_crossfadeFramesTotal, qint64(48000 - played));
    QVERIFY(std::abs(cue - (1.0 + 4800 / 48000.0)) < 1e-9);
  }
  void theHandoffContinuesFromTheMatchingIncomingFrame() {
    QMediaPlayer outgoing, incoming;
    AudioPipeline output;
    quiet(output, outgoing);
    // The render runs 24 frames ahead of the incoming timestamps, as Opus
    // does after a seek.
    const QByteArray song = noise(96000, 11);
    const qint64 length = 12000, shift = 24;
    QCOMPARE(output.beginAdaptiveMix(&incoming, "incoming",
                                     song.mid(shift * 8, length * 8), 1.0, 0.0),
             1.0);
    QSignalSpy finished(&output, &AudioPipeline::crossfadeFinished);
    for (qint64 at = 0; finished.isEmpty() && at < 96000; at += 960)
      output.processBuffer(&incoming, block(song, at, 960, output.m_format, 1000000));
    QCOMPARE(finished.size(), 1);
    // The render's last frame is song frame 12023, so 12024 follows it.
    const auto *actual = reinterpret_cast<const float *>(output.m_pending.constData());
    const auto *expected = reinterpret_cast<const float *>(song.constData());
    for (qint64 i = 0; i < 64; ++i)
      QVERIFY(std::abs(actual[(length + i) * 2] - expected[(length + shift + i) * 2]) < 1e-6f);
  }
  void theOutgoingClockPacesTheRenderUntilTheIncomingPlayerStarts() {
    QMediaPlayer outgoing, incoming;
    AudioPipeline output;
    quiet(output, outgoing);
    output.m_adaptiveStartLeadUs = 20000;
    const QByteArray rendered = noise(48000, 5);
    QVERIFY(std::abs(output.beginAdaptiveMix(&incoming, "incoming", rendered, 1.0, 0.0) -
                     1.02) < 1e-9);
    // The incoming player takes its time; the outgoing buffers keep the render moving.
    for (int i = 0; i < 2; ++i)
      output.processBuffer(&outgoing, QAudioBuffer(noise(960, 9), output.m_format, 5000000));
    QCOMPARE(output.m_pending.size(), 1920 * 8);
    // It arrives 10 ms ahead of the render: the render catches up without skipping.
    output.processBuffer(&incoming,
                         block(rendered, 2400, 960, output.m_format, 1000000));
    QCOMPARE(output.m_crossfadeFramesMixed, qint64(3360));
    QCOMPARE(output.m_pending, rendered.left(3360 * 8));
    QCOMPARE(output.m_adaptiveStartLeadUs, qint64(15000));
    // From here the incoming clock leads; stray outgoing buffers are ignored.
    output.processBuffer(&outgoing, QAudioBuffer(noise(960, 9), output.m_format, 5020000));
    QCOMPARE(output.m_crossfadeFramesMixed, qint64(3360));
  }
  void lyricsFollowTheRenderedContentAfterTheHandoff() {
    QMediaPlayer outgoing, incoming;
    AudioPipeline output;
    quiet(output, outgoing);
    // Same 24-frame lead as above: after the join, decoder stamps run 0.5 ms
    // ahead of the audio, and karaoke with a head start is still cheating.
    const QByteArray song = noise(96000, 13);
    const qint64 length = 12000, shift = 24;
    output.beginAdaptiveMix(&incoming, "incoming", song.mid(shift * 8, length * 8),
                            1.0, 0.0);
    QSignalSpy finished(&output, &AudioPipeline::crossfadeFinished);
    qint64 at = 0;
    for (; finished.isEmpty() && at < 96000; at += 960)
      output.processBuffer(&incoming, block(song, at, 960, output.m_format, 1000000));
    QCOMPARE(output.m_clockCorrectionUs, qint64(-500));
    output.processBuffer(&incoming, block(song, at, 960, output.m_format, 1000000));
    // Nothing has played yet, so the speakers still sit on the render's first frame.
    QVERIFY(std::abs(output.audiblePosition() - 1.0) < 1e-6);
  }
  void aMixFinishesWhileTheUiThreadIsBusy() {
    QMediaPlayer outgoing, incoming;
    AudioEngineOutput engine;
    QSignalSpy finished(&engine, &AudioEngineOutput::crossfadeFinished);
    mixOnTheAudioThread(engine, outgoing, incoming);
    // This thread plays the stalled UI: no events, just a nap.
    QThread::msleep(300);
    QVERIFY(!mixing(engine));
    QCOMPARE(finished.size(), 0);
    QTRY_COMPARE(finished.size(), 1);
  }
  void aCancelThatArrivesAfterTheMixFinishedCommitsTheSwitch() {
    QMediaPlayer outgoing, incoming;
    AudioEngineOutput engine;
    QSignalSpy finished(&engine, &AudioEngineOutput::crossfadeFinished);
    mixOnTheAudioThread(engine, outgoing, incoming);
    QThread::msleep(300);
    QVERIFY(!mixing(engine));
    // The new song is already playing, so the caller finishes the switch itself
    // and the queued finish is stale.
    QVERIFY(!engine.cancelCrossfade());
    QTest::qWait(100);
    QCOMPARE(finished.size(), 0);
  }
  void aCancelDuringTheMixStopsIt() {
    QMediaPlayer outgoing, incoming;
    AudioPipeline output;
    quiet(output, outgoing);
    QCOMPARE(output.beginAdaptiveMix(&incoming, "incoming", samples(4800, 0.1f, 0.2f), 1.0, 0.0), 1.0);
    QVERIFY(output.cancelCrossfade());
    QVERIFY(!output.crossfadeActive());
  }
};
QTEST_GUILESS_MAIN(AdaptiveMixOutputTest)
#include "adaptive_mix_output_test.moc"
