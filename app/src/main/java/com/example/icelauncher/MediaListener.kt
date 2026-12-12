package com.example.icelauncher

import android.service.notification.NotificationListenerService

// Пустая служба. Её наличие и разрешение «Доступ к уведомлениям»
// позволяют лаунчеру видеть, какой трек сейчас играет.
class MediaListener : NotificationListenerService()
