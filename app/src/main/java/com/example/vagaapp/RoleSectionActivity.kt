package com.example.vagaapp
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.vagaapp.databinding.ActivityRoleSelectionBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase

class RoleSelectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRoleSelectionBinding
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRoleSelectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = Firebase.auth

        // **MUDANÇA PRINCIPAL AQUI**
        // Se o utilizador já está autenticado, vai direto para o painel correto
        // em vez de mostrar os botões de seleção.
        if (auth.currentUser != null) {
            goToDashboard()
        }

        binding.buttonDriver.setOnClickListener {
            val intent = Intent(this, LoginActivity::class.java)
            intent.putExtra("USER_TYPE", "driver")
            startActivity(intent)
        }

        binding.buttonOwner.setOnClickListener {
            val intent = Intent(this, LoginActivity::class.java)
            intent.putExtra("USER_TYPE", "owner")
            startActivity(intent)
        }
    }

    // **NOVA FUNÇÃO**
    // Esta função lê o tipo de utilizador guardado e navega para o painel correto.
    private fun goToDashboard() {
        val prefs = getSharedPreferences("VAGA_APP_PREFS", Context.MODE_PRIVATE)
        val userType = prefs.getString("USER_TYPE", null)

        if (userType != null) {
            val intent = if (userType == "driver") {
                Intent(this, DriverMapActivity::class.java)
            } else {
                Intent(this, OwnerDashboardActivity::class.java)
            }
            // Limpa a pilha de activities para que o utilizador não possa voltar
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
        // Se userType for nulo (um erro), o utilizador fica nesta tela para escolher novamente.
    }
}