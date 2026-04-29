package com.institute.app


import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.institute.app.data.network.ApiClient
import com.institute.app.data.network.LoginRequest
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvError: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sessionManager = SessionManager(this)

        // If already logged in, go straight to MainActivity
        if (sessionManager.isLoggedIn()) {
            goToMain()
            return
        }

        setContentView(R.layout.activity_login)

        etEmail     = findViewById(R.id.et_email)
        etPassword  = findViewById(R.id.et_password)
        btnLogin    = findViewById(R.id.btn_login)
        progressBar = findViewById(R.id.progress_bar)
        tvError     = findViewById(R.id.tv_error)

        btnLogin.setOnClickListener { attemptLogin() }
    }

    private fun attemptLogin() {
        val email    = etEmail.text.toString().trim()
        val password = etPassword.text.toString().trim()

        if (email.isEmpty() || password.isEmpty()) {
            tvError.text = "Please enter email and password"
            tvError.visibility = View.VISIBLE
            return
        }

        setLoading(true)
        tvError.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val response = ApiClient.instance.login(LoginRequest(email, password))

                // Save session
                sessionManager.authToken = response.token
                sessionManager.userRole  = response.role
                sessionManager.userName  = response.name

                goToMain()

            } catch (e: Exception) {
                setLoading(false)
                tvError.text = "Invalid email or password"
                tvError.visibility = View.VISIBLE
            }
        }
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        btnLogin.isEnabled     = !loading
        btnLogin.text          = if (loading) "Logging in..." else "Login"
    }
}