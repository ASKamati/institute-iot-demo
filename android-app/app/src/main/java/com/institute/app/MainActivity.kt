package com.institute.app

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.institute.app.ui.admin.AdminDashboardFragment
import com.institute.app.ui.attendance.AttendanceFragment
import com.institute.app.ui.notifications.NotificationsFragment
import com.institute.app.ui.parent.ParentDashboardFragment
import com.institute.app.ui.teacher.TeacherDashboardFragment

class MainActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        sessionManager = SessionManager(this)

        // Action bar styling
        supportActionBar?.apply {
            title = sessionManager.userName ?: "Dashboard"
            subtitle = sessionManager.userRole?.replaceFirstChar { it.uppercase() }
            setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    android.graphics.Color.parseColor("#0D1B2A")
                )
            )
        }

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)

        // Set nav bar colors
        bottomNav.setBackgroundColor(android.graphics.Color.parseColor("#0D1B2A"))
        bottomNav.itemIconTintList = android.content.res.ColorStateList.valueOf(
            android.graphics.Color.parseColor("#F5A623")
        )
        bottomNav.itemTextColor = android.content.res.ColorStateList.valueOf(
            android.graphics.Color.parseColor("#F5A623")
        )

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_map          -> { loadFragment(getHomeFragment()); true }
                R.id.nav_notifications -> { loadFragment(NotificationsFragment()); true }
                R.id.nav_attendance   -> { loadFragment(AttendanceFragment()); true }
                else -> false
            }
        }

        loadFragment(getHomeFragment())
    }

    private fun getHomeFragment(): Fragment {
        return when (sessionManager.userRole) {
            "admin"   -> AdminDashboardFragment()
            "teacher" -> TeacherDashboardFragment()
            else      -> ParentDashboardFragment()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.top_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_logout -> { showLogoutDialog(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showLogoutDialog() {
        AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Logout") { _, _ ->
                sessionManager.clear()
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, fragment)
            .commit()
    }
}