package com.example.vagaapp

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.vagaapp.databinding.ActivityAddSpotBinding
import com.example.vagaapp.model.ParkingSpot
import com.google.android.gms.common.api.Status
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.widget.AutocompleteSupportFragment
import com.google.android.libraries.places.widget.listener.PlaceSelectionListener
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.ktx.Firebase

class AddSpotActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddSpotBinding
    private lateinit var db: FirebaseFirestore

    // Variáveis para guardar os dados do local selecionado
    private var selectedAddress: String? = null
    private var selectedLatLng: GeoPoint? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddSpotBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Habilita o botão de voltar na ActionBar
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        db = FirebaseFirestore.getInstance()

        // Inicializa a API do Places com a sua chave
        if (!Places.isInitialized()) {
            // A chave de API do seu manifesto é usada automaticamente aqui
            Places.initialize(applicationContext, getString(R.string.google_maps_key))
        }

        setupAutocompleteFragment()

        binding.buttonSave.setOnClickListener {
            saveSpot()
        }
    }

    private fun setupAutocompleteFragment() {
        val autocompleteFragment =
            supportFragmentManager.findFragmentById(R.id.autocomplete_fragment)
                    as AutocompleteSupportFragment

        // Define quais campos de dados do local devem ser retornados
        autocompleteFragment.setPlaceFields(listOf(Place.Field.ID, Place.Field.NAME, Place.Field.LAT_LNG))

        // Define um listener para quando um local é selecionado
        autocompleteFragment.setOnPlaceSelectedListener(object : PlaceSelectionListener {
            override fun onPlaceSelected(place: Place) {
                // Guarda o endereço e as coordenadas do local selecionado
                selectedAddress = place.name
                place.latLng?.let {
                    selectedLatLng = GeoPoint(it.latitude, it.longitude)
                }
            }

            override fun onError(status: Status) {
                Log.i("AddSpotActivity", "An error occurred: $status")
                Toast.makeText(applicationContext, "Erro ao procurar local.", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun saveSpot() {
        val description = binding.editTextDescription.text.toString()
        val priceStr = binding.editTextPrice.text.toString()
        val currentUser = Firebase.auth.currentUser

        // Valida se um endereço foi selecionado no autocomplete
        if (selectedAddress == null || selectedLatLng == null) {
            Toast.makeText(this, "Por favor, selecione um endereço na pesquisa.", Toast.LENGTH_SHORT).show()
            return
        }

        if (description.isEmpty() || priceStr.isEmpty()) {
            Toast.makeText(this, "Por favor, preencha a descrição e o preço.", Toast.LENGTH_SHORT).show()
            return
        }

        if (currentUser == null) {
            Toast.makeText(this, "Erro: Utilizador não autenticado.", Toast.LENGTH_SHORT).show()
            return
        }

        val price = priceStr.toDoubleOrNull() ?: 0.0

        val newSpot = ParkingSpot(
            ownerId = currentUser.uid,
            address = selectedAddress!!, // Usamos o endereço selecionado
            description = description,
            pricePerHour = price,
            location = selectedLatLng!!, // Usamos as coordenadas selecionadas
            available = true,
            rented = false
        )

        db.collection("parking_spots")
            .add(newSpot)
            .addOnSuccessListener {
                Toast.makeText(this, "Vaga adicionada com sucesso!", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Erro ao adicionar vaga: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    // Trata o clique no botão de voltar da ActionBar
    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}

