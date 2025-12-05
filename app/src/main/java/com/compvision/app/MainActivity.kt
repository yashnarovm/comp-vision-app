package com.compvision.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.compvision.app.databinding.ActivityMainBinding
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var imageAnalyzer: ImageAnalysis? = null
    private var cameraProvider: ProcessCameraProvider? = null
    
    private lateinit var objectDetector: YOLODetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            Log.d("MainActivity", "onCreate: Starting initialization")
            
            binding = ActivityMainBinding.inflate(layoutInflater)
            setContentView(binding.root)
            
            updateStatus("Инициализация приложения...")
            Log.d("MainActivity", "onCreate: Layout inflated")

            updateStatus("Создание потоков...")
            cameraExecutor = Executors.newSingleThreadExecutor()
            
            Log.d("MainActivity", "onCreate: Initializing YOLO detector")
            updateStatus("Загрузка модели YOLO...")
            
            // Initialize YOLO detector with status callback and object count callback
            objectDetector = YOLODetector(
                this,
                binding.overlay,
                statusCallback = { status ->
                    runOnUiThread {
                        updateStatus(status)
                    }
                },
                objectCountCallback = { counts ->
                    runOnUiThread {
                        updateObjectCounts(counts)
                    }
                }
            )
            
            Log.d("MainActivity", "onCreate: YOLO detector initialized")
            
            if (allPermissionsGranted()) {
                Log.d("MainActivity", "onCreate: Permissions granted, starting camera")
                updateStatus("Запуск камеры...")
                startCamera()
            } else {
                Log.d("MainActivity", "onCreate: Requesting permissions")
                updateStatus("Запрос разрешений...")
                ActivityCompat.requestPermissions(
                    this,
                    REQUIRED_PERMISSIONS,
                    REQUEST_CODE_PERMISSIONS
                )
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error in onCreate: ${e.message}", e)
            if (::binding.isInitialized) {
                updateStatus("Ошибка: ${e.message}")
            }
            Toast.makeText(
                this,
                "Error initializing app: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
            finish()
        }
    }
    
    private fun updateStatus(message: String) {
        try {
            binding.infoText.text = message
            Log.d("MainActivity", "Status: $message")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error updating status: ${e.message}", e)
        }
    }
    
    private fun hideStatus() {
        try {
            binding.topHUDContainer.visibility = View.GONE
            binding.progressBar.visibility = View.GONE
            binding.infoText.visibility = View.GONE
            Log.d("MainActivity", "Status hidden")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error hiding status: ${e.message}", e)
        }
    }
    
    private fun updateObjectCounts(counts: Map<String, Int>) {
        try {
            val totalCount = counts.values.sum()
            
            // Update total count with pulsing animation
            binding.totalCountText.text = totalCount.toString()
            animatePulse(binding.totalCountText)
            
            // Clear and populate class counts
            binding.classCountsContainer.removeAllViews()
            
            if (counts.isEmpty()) {
                binding.objectCountPanel.visibility = View.GONE
            } else {
                binding.objectCountPanel.visibility = View.VISIBLE
                
                // Add class counts sorted by count (descending)
                counts.entries.sortedByDescending { it.value }.forEach { (className, count) ->
                    val classRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = dpToPx(6)
                        }
                    }
                    
                    val classNameView = TextView(this).apply {
                        text = className.uppercase() + ":"
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            setTextAppearance(R.style.HUDClassLabel)
                        } else {
                            @Suppress("DEPRECATION")
                            setTextAppearance(this@MainActivity, R.style.HUDClassLabel)
                        }
                    }
                    
                    val classCountView = TextView(this).apply {
                        text = count.toString()
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            setTextAppearance(R.style.HUDClassCount)
                        } else {
                            @Suppress("DEPRECATION")
                            setTextAppearance(this@MainActivity, R.style.HUDClassCount)
                        }
                    }
                    
                    classRow.addView(classNameView)
                    classRow.addView(classCountView)
                    binding.classCountsContainer.addView(classRow)
                    
                    // Animate class count
                    animatePulse(classCountView)
                }
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error updating object counts: ${e.message}", e)
        }
    }
    
    private fun animatePulse(view: TextView) {
        val animator = ObjectAnimator.ofFloat(view, "alpha", 0.5f, 1.0f).apply {
            duration = 500
            repeatCount = 1
            repeatMode = ValueAnimator.REVERSE
            interpolator = LinearInterpolator()
        }
        animator.start()
    }
    
    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(
            baseContext, it
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                Log.d("MainActivity", "onRequestPermissionsResult: Permissions granted")
                updateStatus("Запуск камеры...")
                startCamera()
            } else {
                Log.w("MainActivity", "onRequestPermissionsResult: Permissions denied")
                updateStatus("Разрешения отклонены")
                Toast.makeText(
                    this,
                    getString(R.string.permission_denied),
                    Toast.LENGTH_SHORT
                ).show()
                finish()
            }
        }
    }

    private fun startCamera() {
        Log.d("MainActivity", "startCamera: Getting camera provider")
        updateStatus("Получение доступа к камере...")
        
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            try {
                Log.d("MainActivity", "startCamera: Camera provider obtained")
                updateStatus("Настройка камеры...")
                
                cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.setSurfaceProvider(binding.cameraPreview.surfaceProvider)
                    }

                Log.d("MainActivity", "startCamera: Preview created")
                
                imageAnalyzer = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also {
                        it.setAnalyzer(cameraExecutor, objectDetector)
                    }

                Log.d("MainActivity", "startCamera: Image analyzer created")
                
                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                cameraProvider?.unbindAll()
                cameraProvider?.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageAnalyzer
                )
                
                Log.d("MainActivity", "startCamera: Camera bound successfully")
                updateStatus("Готово!")
                
                // Hide status after a short delay
                binding.infoText.postDelayed({
                    hideStatus()
                }, 2000)
                
            } catch (exc: Exception) {
                Log.e("MainActivity", "startCamera: Camera binding failed: ${exc.message}", exc)
                updateStatus("Ошибка камеры: ${exc.message}")
                Toast.makeText(
                    this,
                    "Camera binding failed: ${exc.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            cameraExecutor.shutdown()
            if (::objectDetector.isInitialized) {
                objectDetector.close()
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error in onDestroy: ${e.message}", e)
        }
    }

    companion object {
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
    }
}



