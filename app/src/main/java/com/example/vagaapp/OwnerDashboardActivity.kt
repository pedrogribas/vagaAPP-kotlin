package com.example.vagaapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.vagaapp.databinding.ActivityOwnerDashboardBinding
import com.example.vagaapp.model.ParkingSpot
import com.google.firebase.Timestamp
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.firestore.ktx.toObjects
import com.google.firebase.ktx.Firebase
import java.util.concurrent.TimeUnit

class OwnerDashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOwnerDashboardBinding
    private val db = Firebase.firestore
    private val auth = Firebase.auth
    private lateinit var spotsAdapter: SpotsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkUserRole()
        binding = ActivityOwnerDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setupRecyclerView()
        binding.fabAddSpot.setOnClickListener {
            startActivity(Intent(this, AddSpotActivity::class.java))
        }
        onBackPressedDispatcher.addCallback(this) {
            showLogoutConfirmationDialog()
        }
    }

    private fun checkUserRole() {
        val prefs = getSharedPreferences("VAGA_APP_PREFS", Context.MODE_PRIVATE)
        val userType = prefs.getString("USER_TYPE", null)
        if (userType != "owner") {
            logoutAndGoToStart()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_logout -> {
                showLogoutConfirmationDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        showLogoutConfirmationDialog()
        return true
    }

    private fun showLogoutConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Sair")
            .setMessage("Tem a certeza de que deseja sair?")
            .setPositiveButton("Sim") { _, _ ->
                logoutAndGoToStart()
            }
            .setNegativeButton("Não", null)
            .show()
    }

    private fun logoutAndGoToStart() {
        auth.signOut()
        val prefs = getSharedPreferences("VAGA_APP_PREFS", Context.MODE_PRIVATE).edit()
        prefs.clear()
        prefs.apply()
        val intent = Intent(this, RoleSelectionActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun onResume() {
        super.onResume()
        loadOwnerSpots()
    }

    private fun setupRecyclerView() {
        spotsAdapter = SpotsAdapter(
            onRemoveClicked = { spot ->
                showRemoveConfirmationDialog(spot)
            }
        )
        binding.recyclerViewSpots.apply {
            layoutManager = LinearLayoutManager(this@OwnerDashboardActivity)
            adapter = spotsAdapter
        }
    }

    private fun loadOwnerSpots() {
        val ownerId = auth.currentUser?.uid ?: return
        db.collection("parking_spots")
            .whereEqualTo("ownerId", ownerId)
            .addSnapshotListener { snapshots, _ ->
                val spots = snapshots?.toObjects(ParkingSpot::class.java) ?: emptyList()
                spotsAdapter.updateSpots(spots)
            }
    }

    private fun showRemoveConfirmationDialog(spot: ParkingSpot) {
        AlertDialog.Builder(this)
            .setTitle("Remover Vaga")
            .setMessage("Tem a certeza de que deseja remover esta vaga?")
            .setPositiveButton("Sim") { _, _ ->
                removeSpot(spot)
            }
            .setNegativeButton("Não", null)
            .show()
    }

    private fun removeSpot(spot: ParkingSpot) {
        db.collection("parking_spots").document(spot.id)
            .delete()
            .addOnSuccessListener {
                Toast.makeText(this, "Vaga removida com sucesso!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Erro ao remover a vaga.", Toast.LENGTH_SHORT).show()
            }
    }
}

// --- Adapter para o RecyclerView ---

class SpotsAdapter(private val onRemoveClicked: (ParkingSpot) -> Unit) : RecyclerView.Adapter<SpotsAdapter.SpotViewHolder>() {

    private var spots: List<ParkingSpot> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = object : Runnable {
        override fun run() {
            notifyDataSetChanged()
            handler.postDelayed(this, 1000)
        }
    }

    init {
        handler.post(updateRunnable)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        handler.removeCallbacks(updateRunnable)
    }

    class SpotViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val address: TextView = view.findViewById(R.id.text_spot_address)
        val status: TextView = view.findViewById(R.id.text_spot_status)
        val rentalInfo: TextView = view.findViewById(R.id.text_spot_rental_info)
        val removeButton: Button = view.findViewById(R.id.button_remove_spot)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SpotViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_parking_spot, parent, false)
        return SpotViewHolder(view)
    }

    override fun onBindViewHolder(holder: SpotViewHolder, position: Int) {
        val spot = spots[position]
        holder.address.text = spot.address

        if (spot.rented) {
            holder.status.text = "Alugada por: ${spot.rentedByDriverEmail}"
            holder.status.setTextColor(holder.itemView.context.getColor(R.color.red))

            holder.removeButton.visibility = View.GONE
            holder.rentalInfo.visibility = View.VISIBLE

            spot.rentedAt?.let { rentedAt ->
                val elapsedSeconds = TimeUnit.SECONDS.toSeconds(Timestamp.now().seconds - rentedAt.seconds)
                val timeString = String.format(
                    "%02d:%02d:%02d",
                    TimeUnit.SECONDS.toHours(elapsedSeconds),
                    TimeUnit.SECONDS.toMinutes(elapsedSeconds) % 60,
                    elapsedSeconds % 60
                )

                val elapsedHours = elapsedSeconds / 3600.0
                val currentCost = elapsedHours * spot.pricePerHour

                holder.rentalInfo.text = "Tempo: $timeString\nCusto: R$ %.2f".format(currentCost)
            }
        } else {
            holder.status.text = "Disponível"
            holder.status.setTextColor(holder.itemView.context.getColor(R.color.green))

            holder.removeButton.visibility = View.VISIBLE
            holder.rentalInfo.visibility = View.GONE

            holder.removeButton.setOnClickListener {
                onRemoveClicked(spot)
            }
        }
    }

    override fun getItemCount() = spots.size

    fun updateSpots(newSpots: List<ParkingSpot>) {
        this.spots = newSpots
        notifyDataSetChanged()
    }
}