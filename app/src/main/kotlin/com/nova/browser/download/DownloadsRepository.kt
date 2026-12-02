package com.nova.browser.download

interface DownloadsRepository {
    fun get(): DownloadsState
    fun update(state: DownloadsState)
}
