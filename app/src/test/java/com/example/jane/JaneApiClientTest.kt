package com.example.jane

import com.example.jane.data.JaneApiClient
import com.example.jane.data.PendingDeviceAction
import org.junit.Assert.assertTrue
import org.junit.Test

class JaneApiClientTest {
    private val client = JaneApiClient()

    @Test
    fun detectsYoutubeOpenIntentInBurmese() {
        val action = client.detectQuickActionIntent("YouTube ဖွင့်ပေးပါ")
        assertTrue(action is PendingDeviceAction.OpenApp)
    }

    @Test
    fun detectsCalendarReminderIntentInBurmese() {
        val action = client.detectQuickActionIntent("မနက်ဖြန် ပြက္ခဒိန် သတိပေးထည့်ပေး")
        assertTrue(action is PendingDeviceAction.CreateCalendarEvent)
    }
}
