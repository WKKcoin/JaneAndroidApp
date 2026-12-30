package com.example.jane.actions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

data class ContactMatch(val displayName: String, val phoneNumber: String)

data class ActionResult(val ok: Boolean, val messageMy: String)

/**
 * Permission-gated Android device controls.
 * Consequential actions (calls, SMS, calendar events) should ONLY be called
 * after explicit confirmation in the UI layer.
 */
class DeviceActionsManager(private val context: Context) {

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun openInstalledApp(appName: String, packageName: String? = null): ActionResult {
        return try {
            val pm = context.packageManager
            val intent = if (!packageName.isNullOrBlank()) {
                pm.getLaunchIntentForPackage(packageName)
            } else {
                findLaunchIntentByName(appName)
            }
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ActionResult(true, "$appName အက်ပ်ကို ဖွင့်လိုက်ပါပြီ။")
            } else {
                ActionResult(false, "$appName အက်ပ်ကို ဖုန်းထဲတွင် ရှာမတွေ့ပါ။")
            }
        } catch (e: Exception) {
            ActionResult(false, "အက်ပ်ဖွင့်၍ မရနိုင်ပါ: ${e.localizedMessage}")
        }
    }

    private fun findLaunchIntentByName(query: String): Intent? {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().contains(query, ignoreCase = true)
        }
        return match?.activityInfo?.packageName?.let { pm.getLaunchIntentForPackage(it) }
    }

    fun initiateCall(phoneNumber: String, directCall: Boolean): ActionResult {
        return try {
            val sanitized = phoneNumber.trim()
            if (sanitized.isBlank()) return ActionResult(false, "ဖုန်းနံပါတ် မပြည့်စုံပါ။")

            val useDirect = directCall && hasPermission(Manifest.permission.CALL_PHONE)
            val action = if (useDirect) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:$sanitized")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            if (useDirect) {
                ActionResult(true, "$sanitized သို့ ဖုန်းခေါ်ဆိုနေပါပြီ။")
            } else {
                ActionResult(true, "ဖုန်းခေါ်ရန် Dialer ကို ဖွင့်ပေးလိုက်ပါပြီ။")
            }
        } catch (e: Exception) {
            ActionResult(false, "ဖုန်းခေါ်ဆို၍ မရနိုင်ပါ: ${e.localizedMessage}")
        }
    }

    fun sendConfirmedSms(phoneNumber: String, body: String): ActionResult {
        val number = phoneNumber.trim()
        if (number.isBlank() || body.isBlank()) {
            return ActionResult(false, "ဖုန်းနံပါတ် သို့မဟုတ် စာသား မပြည့်စုံပါ။")
        }
        return try {
            if (hasPermission(Manifest.permission.SEND_SMS)) {
                val smsManager = context.getSystemService(SmsManager::class.java)
                smsManager.sendTextMessage(number, null, body, null, null)
                ActionResult(true, "$number ထံသို့ SMS ပို့လိုက်ပါပြီ။")
            } else {
                // Safe fallback: open the user's SMS composer pre-filled
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
                    putExtra("sms_body", body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ActionResult(true, "SMS permission မရှိသေးသဖြင့် SMS အက်ပ်ထဲတွင် အသင့်ရေးပေးလိုက်ပါပြီ။")
            }
        } catch (e: Exception) {
            ActionResult(false, "SMS ပို့၍ မရနိုင်ပါ: ${e.localizedMessage}")
        }
    }

    fun searchContacts(query: String, limit: Int = 5): List<ContactMatch> {
        if (!hasPermission(Manifest.permission.READ_CONTACTS) || query.isBlank()) return emptyList()
        val matches = mutableListOf<ContactMatch>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$query%")
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            args,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && matches.size < limit) {
                matches.add(ContactMatch(cursor.getString(nameIdx), cursor.getString(numIdx)))
            }
        }
        return matches
    }

    fun createCalendarEvent(
        title: String,
        startTimeMillis: Long,
        durationMinutes: Int,
        notes: String
    ): ActionResult {
        return try {
            val endMillis = startTimeMillis + durationMinutes * 60_000L
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.Events.DESCRIPTION, notes)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startTimeMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "ပြက္ခဒိန်တွင် “$title” ထည့်ရန် ဖွင့်ပေးလိုက်ပါပြီ။")
        } catch (e: Exception) {
            ActionResult(false, "ပြက္ခဒိန်ပွဲ ဖန်တီး၍ မရနိုင်ပါ: ${e.localizedMessage}")
        }
    }
}
