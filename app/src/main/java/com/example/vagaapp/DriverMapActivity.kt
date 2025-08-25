package com.example.vagaapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Menu
import android.view.MenuItem
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.vagaapp.model.ParkingSpot
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.firebase.Timestamp
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.firestore.ktx.toObjects
import com.google.firebase.ktx.Firebase
import java.util.concurrent.TimeUnit

class DriverMapActivity : AppCompatActivity(), OnMapReadyCallback, GoogleMap.OnMarkerClickListener {

    private var map: GoogleMap? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val db = Firebase.firestore
    private val auth = Firebase.auth
    private var currentLocation: LatLng? = null

    private lateinit var bottomSheetBehavior: BottomSheetBehavior<LinearLayout>
    private lateinit var textAddress: TextView
    private lateinit var textDescription: TextView
    private lateinit var textPrice: TextView
    private lateinit var btnTraceRoute: Button
    private lateinit var btnRentSpot: Button

    private var myRentedSpot: ParkingSpot? = null

    // Temporizador
    private val handler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            myRentedSpot?.let { spot ->
                spot.rentedAt?.let { rentedAt ->
                    val secondsElapsed = TimeUnit.SECONDS.toSeconds(Timestamp.now().seconds - rentedAt.seconds)
                    val timeString = String.format(
                        "%02d:%02d:%02d",
                        TimeUnit.SECONDS.toHours(secondsElapsed),
                        TimeUnit.SECONDS.toMinutes(secondsElapsed) % 60,
                        secondsElapsed % 60
                    )
                    textPrice.text = "Tempo: $timeString"
                }
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_driver_map)
        checkUserRole()
        requestNotificationPermission()
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        val mapFragment = supportFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)
        setupBottomSheet()
        onBackPressedDispatcher.addCallback(this) { showLogoutConfirmationDialog() }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopRentalTimer()
    }

    private fun setupBottomSheet() {
        val bottomSheetLayout = findViewById<LinearLayout>(R.id.bottom_sheet_layout)
        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheetLayout)
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN
        textAddress = findViewById(R.id.text_spot_address_details)
        textDescription = findViewById(R.id.text_spot_description_details)
        textPrice = findViewById(R.id.text_spot_price_details)
        btnTraceRoute = findViewById(R.id.button_trace_route)
        btnRentSpot = findViewById(R.id.button_rent_spot)
    }

    override fun onMapReady(googleMap: GoogleMap) {
        map = googleMap
        map?.setOnMarkerClickListener(this)
        map?.setOnMapClickListener { bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN }
        checkLocationPermissionAndCenterMap()
    }

    override fun onMarkerClick(marker: Marker): Boolean {
        val spot = marker.tag as? ParkingSpot ?: return true
        showSpotDetails(spot)
        return true
    }

    private fun showSpotDetails(spot: ParkingSpot) {
        textAddress.text = spot.address
        textDescription.text = spot.description

        if (spot.rented && spot.rentedByDriverId == auth.currentUser?.uid) {
            btnRentSpot.text = "Finalizar Aluguel"
            btnRentSpot.setOnClickListener { showEndRentalConfirmationDialog(spot) }
            startRentalTimer()
        } else {
            btnRentSpot.text = "Alugar Agora"
            btnRentSpot.setOnClickListener { showRentConfirmationDialog(spot) }
            textPrice.text = "R$ ${"%.2f".format(spot.pricePerHour)} / hora"
            stopRentalTimer()
        }

        btnTraceRoute.setOnClickListener { traceRoute(spot) }
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
    }

    private fun startRentalTimer() {
        handler.post(timerRunnable)
    }

    private fun stopRentalTimer() {
        handler.removeCallbacks(timerRunnable)
    }

    private fun traceRoute(spot: ParkingSpot) {
        spot.location?.let {
            val gmmIntentUri = Uri.parse("google.navigation:q=${it.latitude},${it.longitude}")
            val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
            mapIntent.setPackage("com.google.android.apps.maps")
            if (mapIntent.resolveActivity(packageManager) != null) {
                startActivity(mapIntent)
            } else {
                Toast.makeText(this, "A aplicação Google Maps não está instalada.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showRentConfirmationDialog(spot: ParkingSpot) {
        AlertDialog.Builder(this)
            .setTitle("Alugar Vaga")
            .setMessage("Tem a certeza de que deseja alugar a vaga em ${spot.address}?")
            .setPositiveButton("Sim, Alugar") { _, _ -> rentSpot(spot) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun rentSpot(spot: ParkingSpot) {
        val driver = auth.currentUser ?: return
        val spotRef = db.collection("parking_spots").document(spot.id)
        spotRef.update(
            mapOf(
                "rented" to true,
                "rentedByDriverId" to driver.uid,
                "rentedByDriverEmail" to driver.email,
                "rentedAt" to Timestamp.now()
            )
        ).addOnSuccessListener {
            Toast.makeText(this, "Vaga alugada com sucesso!", Toast.LENGTH_SHORT).show()
            bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN
            showRentalNotification(spot)
            traceRoute(spot)
        }.addOnFailureListener {
            Toast.makeText(this, "Erro ao alugar a vaga.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showEndRentalConfirmationDialog(spot: ParkingSpot) {
        AlertDialog.Builder(this)
            .setTitle("Finalizar Aluguel")
            .setMessage("Deseja finalizar o aluguel desta vaga?")
            .setPositiveButton("Sim") { _, _ -> endRental(spot) }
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
                bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN
                hideRentalNotification()
                stopRentalTimer()
            }
    }

    private fun loadAllSpots() {
        val userLocation = currentLocation ?: return
        val driverId = auth.currentUser?.uid ?: return

        db.collection("parking_spots")
            .addSnapshotListener { snapshots, e ->
                if (e != null) { return@addSnapshotListener }
                map?.clear()
                myRentedSpot = null
                val spots = snapshots?.toObjects<ParkingSpot>() ?: emptyList()

                myRentedSpot = spots.find { it.rentedByDriverId == driverId }

                if (myRentedSpot != null) {
                    myRentedSpot!!.location?.let {
                        val spotLocation = LatLng(it.latitude, it.longitude)
                        val marker = map?.addMarker(
                            MarkerOptions()
                                .position(spotLocation)
                                .title(myRentedSpot!!.address)
                                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
                        )
                        marker?.tag = myRentedSpot
                        showSpotDetails(myRentedSpot!!)
                    }
                } else {
                    spots.filter { it.available && !it.rented }.forEach { spot ->
                        spot.location?.let {
                            val spotLocation = LatLng(it.latitude, it.longitude)
                            val distance = FloatArray(1)
                            Location.distanceBetween(userLocation.latitude, userLocation.longitude, spotLocation.latitude, spotLocation.longitude, distance)
                            if (distance[0] < 5000) {
                                val marker = map?.addMarker(MarkerOptions().position(spotLocation).title(spot.address))
                                marker?.tag = spot
                            }
                        }
                    }
                }
            }
    }

    private fun checkLocationPermissionAndCenterMap() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            map?.isMyLocationEnabled = true
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    currentLocation = LatLng(location.latitude, location.longitude)
                    map?.animateCamera(CameraUpdateFactory.newLatLngZoom(currentLocation!!, 15f))
                    loadAllSpots()
                }
            }
        } else {
            requestLocationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private val requestLocationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) { checkLocationPermissionAndCenterMap() }
    }

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Toast.makeText(this, "Permissão para notificações concedida!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Permissão para notificações negada.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun checkUserRole() {
        if (getSharedPreferences("VAGA_APP_PREFS", Context.MODE_PRIVATE).getString("USER_TYPE", null) != "driver") {
            logoutAndGoToStart()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Aluguel de Vaga"
            val descriptionText = "Notificação para acompanhar o tempo do aluguel."
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel("rental_channel", name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showRentalNotification(spot: ParkingSpot) {
        // 1. Verifique se a permissão foi concedida
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // A permissão não foi concedida. Não exiba a notificação.
            // O ideal é pedir a permissão antes, como já fizemos no onCreate.
            return
        }

        // 2. Crie o canal de notificação
        createNotificationChannel()

        val intent = Intent(this, DriverMapActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val notificationBuilder = NotificationCompat.Builder(this, "rental_channel")
            .setSmallIcon(R.drawable.ic_add)
            .setContentTitle("Aluguel de Vaga em Andamento")
            .setContentText("Local: ${spot.address}")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setWhen(spot.rentedAt?.toDate()?.time ?: System.currentTimeMillis())

        // 3. Exiba a notificação (apenas se a permissão estiver OK)
        with(NotificationManagerCompat.from(this)) {
            notify(101, notificationBuilder.build())
        }
    }

    private fun hideRentalNotification() {
        val notificationManager = NotificationManagerCompat.from(this)
        notificationManager.cancel(101)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_my_rentals -> {
                startActivity(Intent(this, MyRentalsActivity::class.java))
                true
            }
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
            .setPositiveButton("Sim") { _, _ -> logoutAndGoToStart() }
            .setNegativeButton("Não", null)
            .show()
    }

    private fun logoutAndGoToStart() {
        auth.signOut()
        getSharedPreferences("VAGA_APP_PREFS", Context.MODE_PRIVATE).edit().clear().apply()
        val intent = Intent(this, RoleSelectionActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}