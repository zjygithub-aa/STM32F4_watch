package com.ovwatch.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.ovwatch.app.ble.BleSppClient
import com.ovwatch.app.protocol.ParsedFrame
import com.ovwatch.app.protocol.ProtocolParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

class MainActivity : AppCompatActivity() {
    private val parser = ProtocolParser()
    private lateinit var bleClient: BleSppClient
    private var simJob: Job? = null
    private val random = Random(System.currentTimeMillis())

    private lateinit var tvStatus: TextView
    private lateinit var etDeviceFilter: EditText
    private lateinit var tvDevice: TextView
    private lateinit var switchSim: Switch
    private lateinit var tvTimestamp: TextView
    private lateinit var tvTemp: TextView
    private lateinit var tvHumi: TextView
    private lateinit var tvHr: TextView
    private lateinit var tvSpo2: TextView
    private lateinit var tvStep: TextView
    private lateinit var tvBat: TextView
    private lateinit var tvWrist: TextView
    private lateinit var tvFall: TextView
    private lateinit var tvFen: TextView
    private lateinit var tvLog: TextView

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val denied = result.filterValues { granted -> !granted }.keys
        if (denied.isEmpty()) {
            appendLog("Permissions granted.")
        } else {
            appendLog("Permissions denied: ${denied.joinToString()}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        initBleClient()
        setupUiActions()
        requestPermissionsIfNeeded()
    }

    private fun bindViews() {
        tvStatus = findViewById(R.id.tvStatus)
        etDeviceFilter = findViewById(R.id.etDeviceFilter)
        tvDevice = findViewById(R.id.tvDevice)
        switchSim = findViewById(R.id.switchSim)
        tvTimestamp = findViewById(R.id.tvTimestamp)
        tvTemp = findViewById(R.id.tvTemp)
        tvHumi = findViewById(R.id.tvHumi)
        tvHr = findViewById(R.id.tvHr)
        tvSpo2 = findViewById(R.id.tvSpo2)
        tvStep = findViewById(R.id.tvStep)
        tvBat = findViewById(R.id.tvBat)
        tvWrist = findViewById(R.id.tvWrist)
        tvFall = findViewById(R.id.tvFall)
        tvFen = findViewById(R.id.tvFen)
        tvLog = findViewById(R.id.tvLog)
    }

    private fun initBleClient() {
        bleClient = BleSppClient(
            onState = { state ->
                runOnUiThread {
                    tvStatus.text = "Status: $state"
                    if (state.startsWith("Connected:")) {
                        tvDevice.text = "Connected device: ${state.removePrefix("Connected: ").trim()}"
                    } else if (state == "Disconnected") {
                        tvDevice.text = "Connected device: -"
                    }
                }
            },
            onLine = { line -> handleIncomingLine(line) },
            onError = { msg ->
                runOnUiThread {
                    appendLog("ERROR: $msg")
                }
            }
        )
    }

    private fun setupUiActions() {
        findViewById<Button>(R.id.btnConnect).setOnClickListener {
            if (switchSim.isChecked) {
                appendLog("Simulation mode enabled. Turn it off to use real Bluetooth.")
                return@setOnClickListener
            }
            if (!hasRequiredPermissions()) {
                requestPermissionsIfNeeded()
                return@setOnClickListener
            }

            val nameHint = etDeviceFilter.text?.toString()?.trim().orEmpty()
            appendLog("Try connect. Hint=$nameHint")
            bleClient.connect(nameHint.ifBlank { null })
        }

        findViewById<Button>(R.id.btnDisconnect).setOnClickListener {
            bleClient.disconnect()
        }

        findViewById<Button>(R.id.btnGet).setOnClickListener {
            sendCommand("OV+GET")
        }
        findViewById<Button>(R.id.btnSubOn).setOnClickListener {
            sendCommand("OV+SUB=1")
        }
        findViewById<Button>(R.id.btnSubOff).setOnClickListener {
            sendCommand("OV+SUB=0")
        }
        findViewById<Button>(R.id.btnAckFall).setOnClickListener {
            sendCommand("OV+ACKFALL")
        }
        findViewById<Button>(R.id.btnFallOn).setOnClickListener {
            sendCommand("OV+FALLEN=1")
        }
        findViewById<Button>(R.id.btnFallOff).setOnClickListener {
            sendCommand("OV+FALLEN=0")
        }
        findViewById<Button>(R.id.btnSyncTime).setOnClickListener {
            val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
            sendCommand("OV+ST=$timestamp")
        }

        switchSim.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                appendLog("Simulation mode ON.")
                bleClient.disconnect()
                startSimulation()
            } else {
                appendLog("Simulation mode OFF.")
                stopSimulation()
            }
        }
    }

    private fun sendCommand(command: String) {
        appendLog("TX: $command")
        bleClient.sendLine(command)
    }

    private fun handleIncomingLine(line: String) {
        runOnUiThread {
            appendLog("RX: $line")
            when (val parsed = parser.parse(line)) {
                is ParsedFrame.Data -> {
                    val data = parsed.value
                    tvTimestamp.text = "Timestamp: ${data.timestamp}"
                    tvBat.text = "Battery: ${data.battery}%"
                    tvTemp.text = "Temperature: ${data.temperature} C"
                    tvHumi.text = "Humidity: ${data.humidity}%"
                    tvHr.text = "Heart Rate: ${data.heartRate}"
                    tvSpo2.text = "SPO2: ${data.spo2}%"
                    tvStep.text = "Steps: ${data.steps}"
                    tvWrist.text = "Wrist State: ${if (data.wrist == 1) "UP" else "DOWN"} (${data.wrist})"
                    tvFall.text = "Fall Alert: ${data.fall}"
                    tvFen.text = "Fall Detect Enabled: ${data.fallEnabled}"
                }
                is ParsedFrame.Fall -> {
                    val fall = parsed.value
                    tvTimestamp.text = "Timestamp: ${fall.timestamp}"
                    tvFall.text = "Fall Alert: 1 (event)"
                    tvStep.text = "Steps: ${fall.steps}"
                }
                is ParsedFrame.Text -> {
                    // already appended by RX logger
                }
                is ParsedFrame.Unknown -> {
                    // keep silent, raw line remains in log
                }
            }
        }
    }

    private fun startSimulation() {
        stopSimulation()
        simJob = lifecycleScope.launch {
            tvStatus.text = "Status: Simulation"
            var steps = 1000
            while (isActive) {
                val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                steps += random.nextInt(1, 8)
                val temp = random.nextInt(20, 31)
                val humi = random.nextInt(45, 76)
                val hr = random.nextInt(62, 98)
                val spo2 = random.nextInt(95, 100)
                val bat = random.nextInt(40, 100)
                val wrist = random.nextInt(0, 2)
                val fall = if (random.nextInt(0, 20) == 0) 1 else 0
                val fen = 1
                val dataLine = "OV+DATA=$timestamp,BAT=$bat,T=$temp,H=$humi,HR=$hr,SPO2=$spo2,STEP=$steps,WRIST=$wrist,FALL=$fall,FEN=$fen"
                handleIncomingLine(dataLine)
                if (fall == 1) {
                    handleIncomingLine("OV+FALL=$timestamp,STEP=$steps")
                }
                delay(2000)
            }
        }
    }

    private fun stopSimulation() {
        simJob?.cancel()
        simJob = null
    }

    private fun appendLog(msg: String) {
        val oldText = tvLog.text?.toString().orEmpty()
        val lines = (oldText.lines() + msg).takeLast(120)
        tvLog.text = lines.joinToString("\n")
    }

    private fun requestPermissionsIfNeeded() {
        if (!hasRequiredPermissions()) {
            permissionLauncher.launch(requiredPermissions())
        }
    }

    private fun hasRequiredPermissions(): Boolean {
        return requiredPermissions().all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    override fun onDestroy() {
        stopSimulation()
        bleClient.disconnect(notify = false)
        super.onDestroy()
    }
}
