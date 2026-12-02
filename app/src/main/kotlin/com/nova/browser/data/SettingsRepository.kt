package com.nova.browser.data

interface SettingsRepository {
    fun get(): Settings
    fun update(settings: Settings)
}
