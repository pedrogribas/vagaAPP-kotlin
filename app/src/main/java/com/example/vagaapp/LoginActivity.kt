package com.example.vagaapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.vagaapp.databinding.ActivityLoginBinding
import com.example.vagaapp.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var auth: FirebaseAuth
    private val db = Firebase.firestore
    private var userType: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        auth = Firebase.auth
        userType = intent.getStringExtra("USER_TYPE")

        binding.buttonLogin.setOnClickListener {
            performLogin()
        }

        binding.buttonRegister.setOnClickListener {
            performRegistration()
        }
    }

    private fun performLogin() {
        val email = binding.editTextEmail.text.toString()
        val password = binding.editTextPassword.text.toString()

        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Preencha todos os campos.", Toast.LENGTH_SHORT).show()
            return
        }

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    // **NOVA VERIFICAÇÃO DE FUNÇÃO**
                    checkUserRoleAndProceed()
                } else {
                    Toast.makeText(baseContext, "E-mail ou senha inválidos.", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun performRegistration() {
        val email = binding.editTextEmail.text.toString()
        val password = binding.editTextPassword.text.toString()

        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Preencha todos os campos.", Toast.LENGTH_SHORT).show()
            return
        }

        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    // **NOVO PASSO: Guardar a função do utilizador na base de dados**
                    saveUserRoleInFirestore()
                } else {
                    Toast.makeText(baseContext, "Falha no registo. O e-mail pode já estar em uso.", Toast.LENGTH_LONG).show()
                }
            }
    }

    private fun saveUserRoleInFirestore() {
        val firebaseUser = auth.currentUser ?: return
        val user = User(
            uid = firebaseUser.uid,
            email = firebaseUser.email,
            role = userType ?: ""
        )

        db.collection("users").document(firebaseUser.uid)
            .set(user)
            .addOnSuccessListener {
                saveUserTypeAndGoToDashboard()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Erro ao guardar dados do utilizador.", Toast.LENGTH_SHORT).show()
                Log.e("LoginActivity", "Error writing user document", e)
            }
    }

    private fun checkUserRoleAndProceed() {
        val firebaseUser = auth.currentUser ?: return

        db.collection("users").document(firebaseUser.uid).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    val storedRole = document.getString("role")
                    // Compara a função guardada com a que o utilizador selecionou agora
                    if (storedRole == userType) {
                        saveUserTypeAndGoToDashboard()
                    } else {
                        // Se as funções não corresponderem, mostra um erro e faz logout
                        val roleInPortuguese = if (storedRole == "driver") "motorista" else "locador"
                        Toast.makeText(this, "Este e-mail está registado como $roleInPortuguese.", Toast.LENGTH_LONG).show()
                        auth.signOut()
                    }
                } else {
                    // Caso raro: utilizador autenticado mas sem registo na base de dados
                    Toast.makeText(this, "Registo do utilizador não encontrado.", Toast.LENGTH_SHORT).show()
                    auth.signOut()
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Erro ao verificar o tipo de utilizador.", Toast.LENGTH_SHORT).show()
                auth.signOut()
            }
    }

    private fun saveUserTypeAndGoToDashboard() {
        val prefs = getSharedPreferences("VAGA_APP_PREFS", Context.MODE_PRIVATE).edit()
        prefs.putString("USER_TYPE", userType)
        prefs.apply()

        val intent = if (userType == "driver") {
            Intent(this, DriverMapActivity::class.java)
        } else {
            Intent(this, OwnerDashboardActivity::class.java)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}