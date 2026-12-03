package com.nova.browser

/**
 * Installs the English text the pure formatter tests were written against. Production installs
 * the real resources in MainActivity.onCreate; unit tests have no Android Resources, so they
 * resolve the same ids here.
 */
object UiTextEnglish {

    fun install() {
        UiText.install { id, args ->
            when (id) {
                R.string.download_starting -> "Starting…"
                R.string.download_size_of -> "${args[0]} of ${args[1]}"
                R.string.download_speed -> "${args[0]}/s"
                R.string.download_time_left_less_minute -> "less than a minute left"
                R.string.download_time_left_minutes -> "about ${args[0]} min left"
                R.string.download_time_left_hours -> "about ${args[0]} h left"
                R.string.download_time_left_hours_minutes -> "about ${args[0]} h ${args[1]} min left"
                R.string.download_failure_save -> "couldn't save the file"
                R.string.download_failure_refused -> "the server refused it"
                R.string.download_failure_connection -> "the connection broke"
                R.string.download_failure_redirects -> "too many redirects"
                R.string.download_failure_no_space -> "not enough space"
                R.string.download_failure_no_storage -> "no storage found"
                R.string.download_failure_resume -> "it couldn't resume"
                R.string.download_failure_exists -> "the file already exists"
                R.string.download_failure_server -> "the server answered ${args[0]}"
                R.string.download_failure_unknown -> "something went wrong"
                R.string.download_detail_file_removed -> "File removed"
                R.string.download_failed_detail -> "Failed · ${args[0]}"
                R.string.download_waiting_network -> "Waiting for network"
                R.string.download_waiting_retry -> "Waiting to retry"
                R.string.download_paused -> "Paused"
                R.string.download_waiting_start -> "Waiting to start"
                R.string.download_chip_count -> "${args[0]} downloads"
                R.string.download_chip_done -> "Downloaded · ${args[0]}"
                R.string.download_chip_failed -> "Download failed · ${args[0]}"
                R.string.download_default_name -> "Download"
                R.string.relative_just_now -> "just now"
                R.string.relative_minutes -> "${args[0]}m ago"
                R.string.relative_hours -> "${args[0]}h ago"
                R.string.relative_days -> "${args[0]}d ago"
                R.string.watch_remaining -> "${args[0]} left"
                R.string.subtitle_number -> "Subtitle ${args[0]}"
                R.string.lang_english -> "English"
                R.string.lang_persian -> "Persian"
                R.string.lang_arabic -> "Arabic"
                R.string.lang_french -> "French"
                R.string.lang_spanish -> "Spanish"
                R.string.lang_german -> "German"
                R.string.lang_italian -> "Italian"
                R.string.lang_turkish -> "Turkish"
                R.string.lang_russian -> "Russian"
                R.string.lang_portuguese -> "Portuguese"
                R.string.lang_hindi -> "Hindi"
                R.string.lang_chinese -> "Chinese"
                R.string.lang_japanese -> "Japanese"
                R.string.lang_korean -> "Korean"
                else -> error("No English text installed for string id $id")
            }
        }
    }
}
