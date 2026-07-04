package com.example.pc02villegas24100370

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.util.*
import kotlinx.coroutines.launch

// Data class para la respuesta de la API
data class ExchangeRateResponse(
    val conversion_rate: Double,
    val conversion_result: Double,
    val result: String
)

// Interfaz de Retrofit
interface ExchangeRateApi {
    @GET("v6/{apiKey}/pair/{base}/{target}/{amount}")
    suspend fun getPairConversion(
        @Path("apiKey") apiKey: String,
        @Path("base") base: String,
        @Path("target") target: String,
        @Path("amount") amount: Double
    ): ExchangeRateResponse
}

// Configuración de Retrofit
val retrofit = Retrofit.Builder()
    .baseUrl("https://v6.exchangerate-api.com/")
    .addConverterFactory(GsonConverterFactory.create())
    .build()

val exchangeRateApi = retrofit.create(ExchangeRateApi::class.java)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen() {
    var amount by remember { mutableStateOf("") }
    var fromCurrency by remember { mutableStateOf("USD") }
    var toCurrency by remember { mutableStateOf("EUR") }
    var resultText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    
    val scope = rememberCoroutineScope()
    val db = FirebaseFirestore.getInstance()
    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    
    val apiKey = "56c054b947f341acdc4f91c1"

    val currencies = listOf("USD", "EUR", "PEN", "GBP", "JPY", "BRL", "MXN")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(32.dp))
        
        Text(
            text = "Conversor de Divisas",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 24.dp)
        )

        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text("Monto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        CurrencyDropdown("De", fromCurrency, currencies) { fromCurrency = it }

        IconButton(onClick = {
            val temp = fromCurrency
            fromCurrency = toCurrency
            toCurrency = temp
        }) {
            Icon(
                imageVector = Icons.Default.SwapVert,
                contentDescription = "Swap"
            )
        }

        CurrencyDropdown("A", toCurrency, currencies) { toCurrency = it }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                val inputAmount = amount.toDoubleOrNull()
                if (inputAmount != null) {
                    if (apiKey == "YOUR_API_KEY") {
                        resultText = "Error: Configura tu API KEY en el código"
                        return@Button
                    }
                    
                    isLoading = true
                    scope.launch {
                        try {
                            val response = exchangeRateApi.getPairConversion(
                                apiKey, fromCurrency, toCurrency, inputAmount
                            )
                            
                            if (response.result == "success") {
                                val converted = response.conversion_result
                                resultText = "$amount $fromCurrency equivalen a ${"%.2f".format(converted)} $toCurrency"
                                
                                // Guardar en Firestore
                                if (currentUser != null) {
                                    val conversion = hashMapOf(
                                        "IdUsuario" to currentUser.uid,
                                        "Monto" to inputAmount,
                                        "MonedaOri" to fromCurrency,
                                        "MonedaDest" to toCurrency,
                                        "Resultado" to converted,
                                        "Fecha" to Calendar.getInstance().time
                                    )
                                    db.collection("Conversiones")
                                        .add(conversion)
                                        .addOnSuccessListener {
                                            println("Firestore: Conversión guardada con éxito")
                                        }
                                        .addOnFailureListener { e ->
                                            println("Firestore Error: ${e.message}")
                                        }
                                }
                            } else {
                                resultText = "Error en la API"
                            }
                        } catch (e: Exception) {
                            resultText = "Error de red: ${e.localizedMessage}"
                        } finally {
                            isLoading = false
                        }
                    }
                } else {
                    resultText = "Por favor, ingrese un monto válido"
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            enabled = !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Convertir")
            }
        }

        if (resultText.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = resultText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        OutlinedButton(
            onClick = {
                auth.signOut()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        ) {
            Text("Cerrar Sesión")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyDropdown(
    label: String,
    selectedCurrency: String,
    currencies: List<String>,
    onCurrencySelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedCurrency,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            currencies.forEach { currency ->
                DropdownMenuItem(
                    text = { Text(currency) },
                    onClick = {
                        onCurrencySelected(currency)
                        expanded = false
                    }
                )
            }
        }
    }
}
