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
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

#pragma once

#include <QAbstractNativeEventFilter>
#include <QObject>
#include <QPointer>
#include <QRect>
#include <QTimer>

class QWindow;

// Reports whether the window is fully covered by other windows or cloaked.
// X11 uses visibility events and Windows polls z-order; other platforms never report occlusion.
class WindowOcclusion final : public QObject, public QAbstractNativeEventFilter
{
    Q_OBJECT

public:
    explicit WindowOcclusion(QObject *parent = nullptr);
    ~WindowOcclusion() override;

    void setWindow(QWindow *window);
    [[nodiscard]] bool occluded() const { return m_occluded; }
    [[nodiscard]] bool externalFullscreen() const { return m_externalFullscreen; }
    static bool isFullscreenFrame(const QRect &frame, const QRect &monitor, bool framedMaximized);

    bool nativeEventFilter(const QByteArray &eventType, void *message, qintptr *result) override;

signals:
    void occludedChanged();
    void externalFullscreenChanged();

private:
    void setOccluded(bool value);
    void watchX11();
    void pollWindows();

    QPointer<QWindow> m_window;
    QTimer m_timer;
    bool m_occluded{false};
    bool m_externalFullscreen{false};
    bool m_filterInstalled{false};
};
