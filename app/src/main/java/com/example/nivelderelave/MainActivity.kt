package com.example.nivelderelave

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import android.os.Build
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.google.firebase.auth.FirebaseAuth
private val Navy = Color(0xFF071A33)
private val NavyButton = Color(0xFF0B2D50)
private val Page = Color(0xFFF3F6FA)
private val Blue = Color(0xFF5EB7F2)
private val Muted = Color(0xFF728197)
private val Red = Color(0xFFD93636)
private val Green = Color(0xFF16845C)
private val Border = Color(0xFFE3E9EF)

data class Reading(
    val date: String,
    val time: String,
    val level: Int,
    val distance: Double
)

class MainActivity : ComponentActivity() {
    private val locationRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        if (hasLocation()) openApp() else {
            Toast.makeText(this, "La ubicación es obligatoria", Toast.LENGTH_LONG).show()
            finishAndRemoveTask()
        }
    }
    private val notificationRequest = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private fun hasLocation() = listOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ).any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (hasLocation()) openApp() else locationRequest.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ))
    }

    private fun openApp() {
        FirebaseAuth.getInstance().signOut()
        setContent {
            MaterialTheme {
                RelaveApp { message -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun RelaveApp(onMessage: (String) -> Unit) {
    var loggedIn by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Page) {
        if (!loggedIn) LoginScreen(onLogin = { loggedIn = true })
        else DashboardScreen(onLogout = { FirebaseAuth.getInstance().signOut(); loggedIn = false }, onMessage = onMessage)
    }
}

@Composable
fun LoginScreen(onLogin: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Navy)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 22.dp)
                .padding(top = 70.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandMark(large = true)
            Spacer(Modifier.height(14.dp))
            Text("Relave IoT", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text("Monitoreo inteligente y seguro", color = Color(0xFF99AEC5), fontSize = 12.sp)
            Spacer(Modifier.height(34.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(23.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 25.dp)) {
                    Text("BIENVENIDO", color = Color(0xFF4376A6), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("Inicia sesión", color = Navy, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Ingresa con tu cuenta autorizada para continuar.", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(22.dp))

                    FieldLabel("Correo electrónico")
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("nombre@empresa.cl", fontSize = 12.sp) },
                        leadingIcon = { Text("◎", color = Muted, fontSize = 20.sp) },
                        shape = RoundedCornerShape(11.dp),
                        colors = fieldColors()
                    )
                    Spacer(Modifier.height(13.dp))
                    FieldLabel("Contraseña")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        leadingIcon = { Text("▣", color = Muted, fontSize = 18.sp) },
                        trailingIcon = {
                            TextButton(onClick = { showPassword = !showPassword }) {
                                Text(if (showPassword) "Ocultar" else "Ver", fontSize = 11.sp)
                            }
                        },
                        shape = RoundedCornerShape(11.dp),
                        colors = fieldColors()
                    )
                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = Red, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            if (email.isBlank() || password.isBlank()) {
                                error = "Completa todos los campos."
                            } else {
                                loading = true
                                error = ""
                                val auth = FirebaseAuth.getInstance()
                                auth.signInWithEmailAndPassword(email.trim(), password)
                                    .addOnSuccessListener { result ->
                                        val uid = result.user?.uid
                                        if (uid == null) {
                                            auth.signOut()
                                            loading = false
                                            error = "No se pudo identificar al usuario."
                                        } else {
                                            FirebaseFirestore.getInstance().collection("usuarios")
                                                .document(uid).get(com.google.firebase.firestore.Source.SERVER)
                                                .addOnSuccessListener { doc ->
                                                    loading = false
                                                    if (doc.exists()) {
                                                        password = ""
                                                        onLogin()
                                                    } else {
                                                        auth.signOut()
                                                        error = "Usuario no autorizado."
                                                    }
                                                }
                                                .addOnFailureListener {
                                                    auth.signOut()
                                                    loading = false
                                                    error = "No se pudo verificar la autorización."
                                                }
                                        }
                                    }
                                    .addOnFailureListener {
                                        auth.signOut()
                                        loading = false
                                        error = "No se pudo iniciar sesión. Revisa tus credenciales y conexión."
                                    }
                            }
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().height(49.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyButton)
                    ) {
                        Text(if (loading) "Verificando..." else "Iniciar sesión", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text("›", fontSize = 22.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("▣  Acceso seguro para personal autorizado", color = Color(0xFF8795A7), fontSize = 9.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
        Text(
            "Arduino UNO R4 WiFi · v1.0",
            color = Color(0xFF70859D),
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)
        )
    }
}

@Composable
fun DashboardScreen(onLogout: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val service = remember { ArduinoService() }
    val transmisor = remember { TransmisorService(context.applicationContext) }
    val comandoService = remember { ComandoService() }
    val scope = rememberCoroutineScope()
    var comandoPendiente by remember { mutableStateOf(false) }
    var comandoDisponible by remember { mutableStateOf(false) }
    var enviandoComando by remember { mutableStateOf(false) }
    var estadoComando by remember { mutableStateOf("Consultando comandos...") }
    var esTransmisor by remember { mutableStateOf(false) }
    val preferences = remember { context.getSharedPreferences("relave_config", android.content.Context.MODE_PRIVATE) }
    var ip by remember { mutableStateOf(preferences.getString("arduino_ip", "") ?: "") }
    var automatico by remember { mutableStateOf(preferences.getBoolean("arduino_auto", true)) }
    var activeIp by remember { mutableStateOf<String?>(null) }
    var intentoBusqueda by remember { mutableStateOf(0) }
    var permisoSolicitado by remember { mutableStateOf(false) }
    var connectionStatus by remember { mutableStateOf("Modo remoto: consultando Firebase") }
    var operator by remember { mutableStateOf(false) }
    var localPermission by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 37 ||
                ContextCompat.checkSelfPermission(context, "android.permission.ACCESS_LOCAL_NETWORK") == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        localPermission = granted
        if (!granted) connectionStatus = "Permiso de red local denegado. Modo remoto."
    }
    DisposableEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val listener = uid?.let {
            FirebaseFirestore.getInstance().collection("usuarios").document(it)
                .addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
                    operator = error == null && doc != null && !doc.metadata.isFromCache &&
                            doc.getString("rol") == "operador"
                }
        }
        onDispose { listener?.remove() }
    }
    LaunchedEffect(operator, automatico, localPermission, intentoBusqueda) {
        activeIp = null
        esTransmisor = false
        if (!operator || !automatico) {
            connectionStatus = "Modo remoto: consultando Firebase"
            return@LaunchedEffect
        }
        if (!localPermission) {
            if (!permisoSolicitado && Build.VERSION.SDK_INT >= 37) {
                permisoSolicitado = true
                permissionLauncher.launch("android.permission.ACCESS_LOCAL_NETWORK")
            }
            return@LaunchedEffect
        }
        if (activity == null) return@LaunchedEffect
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            activeIp = null
            try {
                while (true) {
                    try {
                        if (activeIp == null) {
                            connectionStatus = "Buscando Arduino en la red local..."
                            val guardada = preferences.getString("arduino_ip", "").orEmpty()
                            val encontrada = service.buscarArduino(listOf(guardada).filter { it.isNotBlank() })
                                ?: service.descubrirArduino()
                            if (encontrada != null) {
                                activeIp = encontrada
                                ip = encontrada
                                preferences.edit().putString("arduino_ip", encontrada).apply()
                            }
                        }
                        if (activeIp != null) {
                            val datos = service.obtenerDatos()
                            if (datos == null) {
                                esTransmisor = false
                                activeIp = null
                                connectionStatus = "Conexión perdida. Modo remoto; reintentando."
                            } else {
                                val direccion = activeIp
                                val medicion = service.prepararMedicion(datos)
                                if (medicion == null) {
                                    esTransmisor = false
                                    connectionStatus = "Arduino conectado, sensor sin lectura válida."
                                } else if (direccion != null && transmisor.solicitarTransmision(direccion, medicion)) {
                                    esTransmisor = true
                                    connectionStatus = "Teléfono transmisor: medición guardada en Firebase."
                                    val comando = comandoService.obtenerComandoPendiente()
                                    if (comando != null) {
                                        // Renovar la autorización antes de enviar una orden HTTP.
                                        if (transmisor.solicitarTransmision(direccion)) {
                                            currentCoroutineContext().ensureActive()
                                            val resultado = if (comandoService.comandoExpirado(comando)) {
                                                "expirado"
                                            } else if (service.ejecutarComando(comando.accion)) {
                                                "ejecutado"
                                            } else {
                                                "error"
                                            }
                                            val nuevaMedicion = service.obtenerDatos()?.let {
                                                service.prepararMedicion(it)
                                            }
                                            val confirmado = transmisor.confirmarComando(
                                                direccion, comando.id, resultado, nuevaMedicion
                                            )
                                            if (!confirmado) {
                                                connectionStatus = "No se pudo registrar el resultado del comando."
                                            }
                                        } else {
                                            esTransmisor = false
                                            connectionStatus = "Modo remoto: autorización del transmisor perdida."
                                        }
                                    }
                                } else {
                                    esTransmisor = false
                                    connectionStatus = "Modo remoto: transmisión no autorizada o sin conexión a Firebase; reintentando."
                                }
                            }
                        } else {
                            esTransmisor = false
                            connectionStatus = "Arduino no encontrado. Modo remoto; reintentando."
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        esTransmisor = false
                        activeIp = null
                        connectionStatus = "Error de conexión. Modo remoto; reintentando."
                    }
                    delay(10000)
                }
            } finally {
                esTransmisor = false
                activeIp = null
            }
        }
    }
    var selectedTab by remember { mutableStateOf(0) }
    var reading by remember { mutableStateOf<Reading?>(null) }
    var history by remember { mutableStateOf<List<Reading>>(emptyList()) }
    var lastMillis by remember { mutableStateOf(0L) }
    var serverData by remember { mutableStateOf(false) }
    var firebaseStatus by remember { mutableStateOf("Verificando conexión...") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var status by remember { mutableStateOf("Esperando mediciones del Arduino") }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    DisposableEffect(Unit) {
        val db = FirebaseFirestore.getInstance()
        val device = db.collection("depositos").document("principal")
        val current = device.addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            serverData = error == null && doc != null && !doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()
            firebaseStatus = when {
                error != null -> "Error al consultar Firebase"
                doc == null || doc.metadata.isFromCache -> "Sin confirmación del servidor"
                doc.metadata.hasPendingWrites() -> "Sincronizando medición"
                else -> "Conectado a Firebase"
            }
            reading = if (error == null) doc?.let { parseReading(it) } else null
            lastMillis = doc?.getTimestamp("ultimaLectura")?.toDate()?.time ?: 0L
            status = if (error != null) "No se pudo consultar Firebase" else "Esperando mediciones recientes"
        }
        val notificaciones = NotificacionService(context)
        val eventosConocidos = mutableSetOf<String>()
        var historialInicializado = false
        val uidSesion = FirebaseAuth.getInstance().currentUser?.uid

        val events = device.collection("historial")
            .orderBy("ultimaLectura", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener(MetadataChanges.INCLUDE) { docs, error ->
                if (error != null || docs == null) {
                    history = emptyList()
                    return@addSnapshotListener
                }
                history = docs.documents.mapNotNull { parseReading(it) }

                // Ignorar datos locales y escrituras sin confirmar.
                if (docs.metadata.isFromCache || docs.metadata.hasPendingWrites()) {
                    return@addSnapshotListener
                }
                if (uidSesion == null || FirebaseAuth.getInstance().currentUser?.uid != uidSesion) {
                    return@addSnapshotListener
                }

                // La primera consulta solo establece el historial conocido.
                if (!historialInicializado) {
                    eventosConocidos.addAll(docs.documents.map { it.id })
                    historialInicializado = true
                    return@addSnapshotListener
                }

                // Procesar cada evento nuevo una sola vez durante esta sesión.
                for (evento in docs.documents.asReversed()) {
                    if (!eventosConocidos.add(evento.id)) continue
                    if (evento.getBoolean("critico") != true) continue
                    val lectura = parseReading(evento) ?: continue
                    notificaciones.mostrarAlertaCritica(lectura.level, lectura.distance)
                }
            }
        onDispose { current.remove(); events.remove() }
    }
    DisposableEffect(Unit) {
        val listener = FirebaseFirestore.getInstance().collection("comandos")
            .document("principal").addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
                comandoDisponible = error == null && doc != null && doc.exists() &&
                        !doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()
                comandoPendiente = doc?.getBoolean("pendiente") == true
                estadoComando = if (!comandoDisponible) {
                    "Sin confirmación de comandos desde Firebase"
                } else when (doc?.getString("estado")) {
                    "pendiente" -> "Orden pendiente de ejecución"
                    "ejecutado" -> "Última orden confirmada por el Arduino"
                    "error" -> "No se pudo confirmar la última orden"
                    "expirado" -> "La última orden expiró"
                    else -> "Control remoto disponible"
                }
            }
        onDispose { listener.remove() }
    }

    fun solicitarOrden(accion: String) {
        if (!operator || !comandoDisponible || comandoPendiente || enviandoComando) return
        enviandoComando = true
        scope.launch {
            try {
                val enviado = comandoService.solicitarComando(accion)
                onMessage(if (enviado) "Orden enviada a Firebase" else "No se pudo enviar la orden")
            } finally {
                enviandoComando = false
            }
        }
    }

    val live = serverData && reading != null && lastMillis > 0 && now - lastMillis in -5000L..30000L

    Column(Modifier.fillMaxSize().background(Page)) {
        Column(Modifier.fillMaxWidth().background(Navy)) {
            Row(
                Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Relave IoT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("", color = Color.White, fontSize = 10.sp)
            }
            Row(
                Modifier.fillMaxWidth().height(78.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMark()
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(when (selectedTab) { 0 -> "Monitoreo"; 1 -> "Historial"; else -> "Configuración" }, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(when (selectedTab) { 0 -> "Depósito principal"; 1 -> "Eventos de nivel crítico"; else -> "Ajustes del sistema" }, color = Color(0xFF8FA7C0), fontSize = 9.sp)
                    }
                }
                IconButton(onClick = onLogout) {
                    Text("↪", color = Color(0xFFA7BAD0), fontSize = 24.sp)
                }
            }
        }

        Box(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 15.dp, vertical = 14.dp)
            ) {
                if (selectedTab == 0) {
                    MonitoringContent(
                        reading = if (live) reading else null,
                        status = status,
                        controlHabilitado = operator && comandoDisponible && !comandoPendiente && !enviandoComando,
                        estadoComando = if (enviandoComando) "Enviando orden..." else estadoComando,
                        onApagarRojo = { solicitarOrden(ComandoService.APAGAR_ROJO) },
                        onAutomatico = { solicitarOrden(ComandoService.ACTIVAR_AUTOMATICO) }
                    )
                } else if (selectedTab == 1) {
                    HistoryContent(history)
                } else {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(15.dp)) {
                            SmallLabel("CONEXIÓN ARDUINO")
                            Text(connectionStatus, color = Muted, fontSize = 12.sp)
                            if (operator) {
                                OutlinedTextField(
                                    value = ip,
                                    onValueChange = { ip = it },
                                    label = { Text("IP del Arduino") },
                                    placeholder = { Text("192.168.1.105") },
                                    singleLine = true,
                                    enabled = activeIp == null,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(onClick = {
                                    val address = ip.trim()
                                    val parts = address.split('.')
                                    if (parts.size != 4 || parts.any { part ->
                                            part.isEmpty() || !part.all { it in '0'..'9' } ||
                                                    (part.toIntOrNull() ?: -1) !in 0..255
                                        }) {
                                        onMessage("Ingresa una dirección IPv4 válida")
                                    } else {
                                        preferences.edit().putString("arduino_ip", address)
                                            .putBoolean("arduino_auto", true).apply()
                                        automatico = true
                                        if (!localPermission) {
                                            permisoSolicitado = true
                                            permissionLauncher.launch("android.permission.ACCESS_LOCAL_NETWORK")
                                        } else {
                                            intentoBusqueda++
                                            connectionStatus = "Buscando Arduino..."
                                        }
                                    }
                                }, enabled = activeIp == null, modifier = Modifier.fillMaxWidth()) {
                                    Text("Conectar por IP")
                                }
                                Button(onClick = {
                                    automatico = true
                                    preferences.edit().putBoolean("arduino_auto", true).apply()
                                    if (!localPermission) {
                                        permisoSolicitado = true
                                        permissionLauncher.launch("android.permission.ACCESS_LOCAL_NETWORK")
                                    } else {
                                        intentoBusqueda++
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Buscar Arduino automáticamente")
                                }
                                OutlinedButton(onClick = {
                                    esTransmisor = false
                                    automatico = false
                                    preferences.edit().putBoolean("arduino_auto", false).apply()
                                    activeIp = null
                                    connectionStatus = "Modo remoto: consultando Firebase"
                                }, enabled = automatico, modifier = Modifier.fillMaxWidth()) {
                                    Text("Usar modo remoto")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(15.dp)) {
                            SmallLabel("FIREBASE")
                            Text(firebaseStatus, color = if (serverData) Green else Muted)
                            Text("Sincronización de mediciones", color = Muted, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(15.dp)) {
                            SmallLabel("MODO DE CONEXIÓN")
                            Text(if (esTransmisor && automatico && operator && localPermission) "Teléfono transmisor" else "Remoto", color = Navy)
                            Text(if (automatico && operator) "Búsqueda y reconexión automática habilitadas" else "Solo consulta de Firebase", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        Row(
            Modifier.fillMaxWidth().height(65.dp).background(Color.White).border(1.dp, Color(0xFFE8EDF2)),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationItem("◉", "Monitoreo", selectedTab == 0) { selectedTab = 0 }
            NavigationItem("◷", "Historial", selectedTab == 1, count = history.size) { selectedTab = 1 }
            NavigationItem("⚙", "Ajustes", selectedTab == 2) { selectedTab = 2 }
        }
    }
}

private fun parseReading(doc: com.google.firebase.firestore.DocumentSnapshot): Reading? {
    val level = doc.getDouble("nivel") ?: return null
    val distance = doc.getDouble("distancia") ?: return null
    val date = doc.getTimestamp("ultimaLectura")?.toDate() ?: return null
    if (!level.isFinite() || level !in 0.0..100.0 || !distance.isFinite() || distance < 0) return null
    return Reading(java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(date),
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(date), level.toInt(), distance)
}

@Composable
fun MonitoringContent(
    reading: Reading?,
    status: String,
    controlHabilitado: Boolean,
    estadoComando: String,
    onApagarRojo: () -> Unit,
    onAutomatico: () -> Unit
) {
    val critical = reading != null && reading.distance <= 10.0
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Text(if (reading != null) "Arduino: medición reciente" else status, color = if (reading != null) Green else Muted)
            Spacer(Modifier.height(16.dp))
            SmallLabel("NIVEL ACTUAL")
            Row(verticalAlignment = Alignment.CenterVertically) {
                LevelGauge(reading?.level)
                Spacer(Modifier.width(16.dp))
                Text(if (reading == null) "Sin datos" else if (critical) "CRÍTICO" else if (reading.distance >= 20.0) "Bajo" else "Normal", color = if (critical) Red else Muted)
            }
            Metric("↔", "Distancia", reading?.let { "%.1f cm".format(it.distance) } ?: "-- cm")
            Metric("◷", "Última lectura", reading?.time ?: "--")
        }
    }
    if (critical) {
        Spacer(Modifier.height(12.dp))
        Text("ALERTA: NIVEL CRÍTICO DEL RELAVE", color = Red, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(15.dp)) {
            SmallLabel("CONTROL AUTORIZADO")
            Text("Control del LED rojo", color = Navy, fontWeight = FontWeight.Bold)
            Text(estadoComando, color = Muted)
            Button(onClick = onApagarRojo, enabled = controlHabilitado, modifier = Modifier.fillMaxWidth()) { Text("Apagar LED rojo") }
            OutlinedButton(onClick = onAutomatico, enabled = controlHabilitado, modifier = Modifier.fillMaxWidth()) { Text("Activar modo automático") }
        }
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("Tomar captura") }
}

@Composable
fun HistoryContent(events: List<Reading>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF3FB))
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("◷", color = Color(0xFF336E9E), fontSize = 25.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("${events.size} eventos críticos", color = Navy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Registros recibidos desde Firebase", color = Muted, fontSize = 9.sp)
            }
        }
    }
    Spacer(Modifier.height(22.dp))
    SmallLabel("MÁS RECIENTES PRIMERO")
    Text("Registro de alertas", color = Navy, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    events.forEachIndexed { index, event ->
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 11.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(1.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(event.date, color = Navy, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("◷  ${event.time} hrs", color = Muted, fontSize = 10.sp)
                    }
                    Surface(color = Color(0xFFFFF0F0), shape = RoundedCornerShape(7.dp)) {
                        Text("● CRÍTICO", color = Color(0xFFC62C2C), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                }
                Spacer(Modifier.height(13.dp))
                HorizontalDivider(color = Color(0xFFE8EDF2))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Nivel del relave", color = Muted, fontSize = 9.sp)
                        Text("${event.level}%", color = Navy, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("Distancia medida", color = Muted, fontSize = 9.sp)
                        Text("${"%.1f".format(event.distance)} cm", color = Navy, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (index == 0) {
                    Spacer(Modifier.height(10.dp))
                    Text("ÚLTIMO EVENTO", color = Color(0xFF4376A6), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
        }
    }
}

@Composable
fun LevelGauge(level: Int?) {
    Box(Modifier.size(106.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawArc(
                color = Color(0xFFEDF1F5),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = Red,
                startAngle = -90f,
                sweepAngle = (level ?: 0).coerceIn(0, 100) * 3.6f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(level?.toString() ?: "--", color = Navy, fontSize = 33.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp)
            Text("%", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
fun Metric(symbol: String, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.widthIn(max = 145.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFEDF5FB)), contentAlignment = Alignment.Center) {
            Text(symbol, color = Color(0xFF336E9E), fontSize = 18.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color(0xFF7A899B), fontSize = 8.sp)
            Text(value, color = Navy, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun NavigationItem(symbol: String, label: String, selected: Boolean, count: Int? = null, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(symbol, color = if (selected) Color(0xFF246A9D) else Muted, fontSize = 20.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = if (selected) Color(0xFF246A9D) else Muted, fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                if (count != null) {
                    Spacer(Modifier.width(4.dp))
                    Text("$count", color = Color.White, fontSize = 8.sp, modifier = Modifier.clip(CircleShape).background(Color(0xFF246A9D)).padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
fun BrandMark(large: Boolean = false) {
    Box(
        Modifier
            .size(if (large) 78.dp else 39.dp)
            .clip(RoundedCornerShape(if (large) 22.dp else 12.dp))
            .background(if (large) Color(0x1AFFFFFF) else Color(0x1A5EB7F2)),
        contentAlignment = Alignment.Center
    ) {
        Text("〰", color = Blue, fontSize = if (large) 42.sp else 25.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FieldLabel(value: String) {
    Text(value, color = Color(0xFF334860), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
}

@Composable
fun SmallLabel(value: String) {
    Text(value, color = Color(0xFF4376A6), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color(0xFF2D81BD),
    unfocusedBorderColor = Color(0xFFDCE4ED),
    focusedContainerColor = Color(0xFFF5F7FA),
    unfocusedContainerColor = Color(0xFFF5F7FA),
    focusedTextColor = Color(0xFF132C47),
    unfocusedTextColor = Color(0xFF132C47),
    cursorColor = Color(0xFF2D81BD)
)
