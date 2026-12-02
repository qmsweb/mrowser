package com.madar.browser.data

interface SettingsRepository {
    fun get(): Settings
    fun update(settings: Settings)
}
