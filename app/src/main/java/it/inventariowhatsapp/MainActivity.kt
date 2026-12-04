package it.inventariowhatsapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var codeField: EditText
    private lateinit var quantityField: EditText
    private lateinit var groupField: EditText
    private lateinit var statusText: TextView
    private lateinit var scanButton: Button
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val processing = AtomicBoolean(false)
    private val prefs by lazy { getSharedPreferences("inventory_settings", MODE_PRIVATE) }
    private var cameraStarted = false
    private var awaitingWhatsAppReturn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        groupField.setText(prefs.getString("preferred_group", ""))
        if (hasCameraPermission()) startCamera()
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 41)
    }

    override fun onResume() {
        super.onResume()
        if (awaitingWhatsAppReturn) {
            awaitingWhatsAppReturn = false
            if (::codeField.isInitialized) codeField.setText("")
            if (::quantityField.isInitialized) quantityField.setText("")
            if (::statusText.isInitialized) statusText.text = "Pronto per il prossimo articolo."
        }
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 12)
            setBackgroundColor(0xFFF7F8FA.toInt())
        }
        val title = TextView(this).apply {
            text = "INVENTARIO WHATSAPP"
            textSize = 23f
            setTextColor(0xFF12352B.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 12)
        }
        root.addView(title)

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        root.addView(previewView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f
        ))

        statusText = TextView(this).apply {
            text = "Inquadra un codice a barre o il codice stampato."
            textSize = 14f
            setTextColor(0xFF455A64.toInt())
            setPadding(0, 10, 0, 8)
        }
        root.addView(statusText)

        codeField = EditText(this).apply {
            hint = "Codice articolo (modificabile)"
            singleLine = true
            textSize = 19f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        root.addView(codeField)

        quantityField = EditText(this).apply {
            hint = "Quantità"
            singleLine = true
            textSize = 22f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        root.addView(quantityField)

        groupField = EditText(this).apply {
            hint = "Nome del gruppo WhatsApp preferito (promemoria)"
            singleLine = true
            textSize = 14f
        }
        root.addView(groupField)

        val saveGroup = Button(this).apply {
            text = "SALVA GRUPPO PREFERITO"
            setOnClickListener {
                prefs.edit().putString("preferred_group", groupField.text.toString().trim()).apply()
                statusText.text = "Nome del gruppo salvato su questo telefono."
            }
        }
        root.addView(saveGroup)

        val manual = Button(this).apply {
            text = "INSERIMENTO MANUALE CODICE"
            setOnClickListener {
                codeField.requestFocus()
                statusText.text = "Digita o correggi il codice articolo."
            }
        }
        root.addView(manual)

        scanButton = Button(this).apply {
            text = "RIPRENDI SCANSIONE"
            setOnClickListener {
                codeField.setText("")
                quantityField.setText("")
                statusText.text = "Inquadra il prossimo articolo."
                if (!cameraStarted && hasCameraPermission()) startCamera()
            }
        }
        root.addView(scanButton)

        val send = Button(this).apply {
            text = "INVIA SU WHATSAPP"
            textSize = 17f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF16834A.toInt())
            setOnClickListener { sendWhatsAppMessage() }
        }
        root.addView(send)

        val note = TextView(this).apply {
            text = "Il messaggio viene preparato; scegli e conferma il gruppo in WhatsApp."
            textSize = 11f
            setTextColor(0xFF607D8B.toInt())
            setPadding(0, 6, 0, 0)
        }
        root.addView(note)
        setContentView(root)
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) startCamera()
        else statusText.text = "Permesso fotocamera negato: puoi usare l'inserimento manuale."
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(cameraExecutor) { proxy ->
                val mediaImage = proxy.image
                if (mediaImage == null || !processing.compareAndSet(false, true)) {
                    proxy.close()
                    return@setAnalyzer
                }
                val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                val barcodeScanner = BarcodeScanning.getClient()
                barcodeScanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                        if (!value.isNullOrBlank()) {
                            runOnUiThread {
                                if (codeField.text.isNullOrBlank()) {
                                    codeField.setText(value.trim().uppercase())
                                    statusText.text = "Codice a barre letto: controlla il risultato."
                                }
                            }
                            proxy.close()
                            processing.set(false)
                            barcodeScanner.close()
                        } else {
                            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            recognizer.process(image)
                                .addOnSuccessListener { result ->
                                    val candidate = findCandidate(result.text)
                                    if (candidate != null) runOnUiThread {
                                        if (codeField.text.isNullOrBlank()) {
                                            codeField.setText(candidate)
                                            statusText.text = "Codice letto tramite OCR: verifica lettere e numeri."
                                        }
                                    }
                                }
                                .addOnCompleteListener {
                                    recognizer.close()
                                    proxy.close()
                                    processing.set(false)
                                    barcodeScanner.close()
                                }
                        }
                    }
                    .addOnFailureListener {
                        proxy.close()
                        processing.set(false)
                        barcodeScanner.close()
                    }
            }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                cameraStarted = true
            } catch (e: Exception) {
                statusText.text = "Impossibile avviare la fotocamera: ${e.localizedMessage}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun findCandidate(text: String): String? {
        val normalized = text.uppercase()
        val pattern = Pattern.compile("(?<![A-Z0-9])[A-Z0-9]{8,20}(?![A-Z0-9])")
        val matcher = pattern.matcher(normalized)
        val candidates = mutableListOf<String>()
        while (matcher.find()) candidates.add(matcher.group())
        if (candidates.isEmpty()) return null

        // Prefer a code found near the label "CODICE"; otherwise prefer the longest candidate.
        val codeIndex = normalized.indexOf("CODICE")
        if (codeIndex >= 0) {
            val near = candidates.firstOrNull {
                val idx = normalized.indexOf(it, codeIndex)
                idx >= 0 && idx - codeIndex < 180
            }
            if (near != null) return near
        }
        return candidates.maxByOrNull { it.length }
    }

    private fun sendWhatsAppMessage() {
        val code = codeField.text.toString().trim().uppercase()
        val qty = quantityField.text.toString().trim()
        if (code.isBlank()) {
            statusText.text = "Inserisci o acquisisci prima il codice articolo."
            return
        }
        if (qty.isBlank() || qty.toLongOrNull() == null) {
            statusText.text = "Inserisci una quantità numerica valida."
            quantityField.requestFocus()
            return
        }
        val preferred = groupField.text.toString().trim()
        prefs.edit().putString("preferred_group", preferred).apply()
        val message = "$code $qty"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        try {
            awaitingWhatsAppReturn = true
            startActivity(Intent.createChooser(intent, "Invia a WhatsApp"))
            statusText.text = "Messaggio pronto: $message"
        } catch (e: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            try {
                awaitingWhatsAppReturn = true
                startActivity(Intent.createChooser(fallback, "Condividi messaggio"))
            } catch (_: Exception) {
                statusText.text = "WhatsApp non risulta installato."
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
