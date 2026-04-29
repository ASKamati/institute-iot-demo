package com.institute.app


import android.content.Context
import android.content.SharedPreferences

class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("institute_prefs", Context.MODE_PRIVATE)

    companion object {
        const val KEY_TOKEN = "auth_token"
        const val KEY_ROLE = "user_role"
        const val KEY_NAME = "user_name"
        const val KEY_STUDENT_ID = "linked_student_id"
    }

    var authToken: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    var userRole: String?
        get() = prefs.getString(KEY_ROLE, null)
        set(value) = prefs.edit().putString(KEY_ROLE, value).apply()

    var userName: String?
        get() = prefs.getString(KEY_NAME, null)
        set(value) = prefs.edit().putString(KEY_NAME, value).apply()

    var linkedStudentId: String?
        get() = prefs.getString(KEY_STUDENT_ID, "STU001")
        set(value) = prefs.edit().putString(KEY_STUDENT_ID, value).apply()

    fun isLoggedIn(): Boolean = authToken != null

    fun clear() = prefs.edit().clear().apply()
}