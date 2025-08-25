package com.example.vagaapp

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.vagaapp.model.ParkingSpot
import com.google.firebase.Timestamp
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.firestore.ktx.toObjects
import com.google.firebase.ktx.Firebase
import java.util.concurrent.TimeUnit

class MyRentalsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var rentalsAdapter: RentalsAdapter
    private val db = Firebase.firestore
    private val auth = Firebase.auth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_rentals)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "Meus Aluguéis Ativos"

        recyclerView = findViewById(R.id.recycler_view_rentals)
        setupRecyclerView()
        loadMyRentals()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun setupRecyclerView() {
        rentalsAdapter = RentalsAdapter(
            onEndRentalClicked = { spot ->
                showEndRentalConfirmationDialog(spot)
            }
        )
        recyclerView.apply {
            layoutManager = LinearLayoutManager(this@MyRentalsActivity)
            adapter = rentalsAdapter
        }
    }

    private fun loadMyRentals() {
        val driverId = auth.currentUser?.uid ?: return
        db.collection("parking_spots")
            .whereEqualTo("rentedByDriverId", driverId)
            .whereEqualTo("rented", true)
            .addSnapshotListener { snapshots, _ ->
                val spots = snapshots?.toObjects(ParkingSpot::class.java) ?: emptyList()
                rentalsAdapter.updateSpots(spots)
            }
    }

    private fun showEndRentalConfirmationDialog(spot: ParkingSpot) {
        AlertDialog.Builder(this)
            .setTitle("Finalizar Aluguel")
            .setMessage("Tem a certeza de que deseja finalizar este aluguel?")
            .setPositiveButton("Sim") { _, _ ->
                endRental(spot)
            }
            .setNegativeButton("Não", null)
            .show()
    }

    private fun endRental(spot: ParkingSpot) {
        db.collection("parking_spots").document(spot.id)
            .update(
                mapOf(
                    "rented" to false,
                    "rentedByDriverId" to null,
                    "rentedByDriverEmail" to null,
                    "rentedAt" to null
                )
            )
            .addOnSuccessListener {
                Toast.makeText(this, "Aluguel finalizado!", Toast.LENGTH_SHORT).show()
            }
    }
}

// --- Adapter para a lista de aluguéis ---
class RentalsAdapter(private val onEndRentalClicked: (ParkingSpot) -> Unit) : RecyclerView.Adapter<RentalsAdapter.RentalViewHolder>() {
    private var spots: List<ParkingSpot> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable: Runnable = object : Runnable {
        override fun run() {
            notifyDataSetChanged()
            handler.postDelayed(this, 1000)
        }
    }

    // Ações do ciclo de vida
    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        handler.post(updateRunnable)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        handler.removeCallbacks(updateRunnable)
    }

    class RentalViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val address: TextView = view.findViewById(R.id.text_rented_spot_address)
        val time: TextView = view.findViewById(R.id.text_rented_spot_time)
        val cost: TextView = view.findViewById(R.id.text_rented_spot_cost)
        val endButton: Button = view.findViewById(R.id.button_end_rental)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RentalViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_rented_spot, parent, false)
        return RentalViewHolder(view)
    }

    override fun onBindViewHolder(holder: RentalViewHolder, position: Int) {
        val spot = spots[position]
        holder.address.text = spot.address

        spot.rentedAt?.let { rentedAt ->
            val now = Timestamp.now().seconds
            val rentedAtSeconds = rentedAt.seconds
            val elapsedSeconds = now - rentedAtSeconds

            val hours = TimeUnit.SECONDS.toHours(elapsedSeconds)
            val minutes = TimeUnit.SECONDS.toMinutes(elapsedSeconds) % 60
            val seconds = elapsedSeconds % 60
            holder.time.text = String.format("Tempo: %02d:%02d:%02d", hours, minutes, seconds)

            val elapsedHours = elapsedSeconds / 3600.0
            val currentCost = elapsedHours * spot.pricePerHour
            holder.cost.text = String.format("Custo: R$ %.2f", currentCost)
        }

        holder.endButton.setOnClickListener { onEndRentalClicked(spot) }
    }

    override fun getItemCount() = spots.size

    fun updateSpots(newSpots: List<ParkingSpot>) {
        this.spots = newSpots
        notifyDataSetChanged()
    }
}