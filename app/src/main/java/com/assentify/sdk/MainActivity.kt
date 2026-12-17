package com.assentify.sdk


import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.assentify.sdk.Core.Constants.ActiveLiveType
import com.assentify.sdk.Core.Constants.BackgroundStyle
import com.assentify.sdk.Core.Constants.BackgroundType
import com.assentify.sdk.Core.Constants.ClickFontWeight
import com.assentify.sdk.Core.Constants.EnvironmentalConditions
import com.assentify.sdk.Core.Constants.FlowEnvironmentalConditions
import com.assentify.sdk.Core.Constants.Language
import com.assentify.sdk.Core.Constants.StepperType
import com.assentify.sdk.Core.Constants.UiLanguage
import com.assentify.sdk.Core.Constants.ValidationStyle
import com.assentify.sdk.Flow.Models.FlowCallBack
import com.assentify.sdk.Flow.Models.FlowCompletedModel
import com.assentify.sdk.RemoteClient.Models.ConfigModel
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class StartConfig(
    val apiKey: String,
    val language: String,
    val enableDetect: Boolean,
    val enableNfc: Boolean,
    val enableQr: Boolean,
    val localMrzScan: Boolean
)

fun copyAssetToInternalStorage(context: Context, assetFileName: String): String? {
    val outFile = File(context.filesDir, assetFileName)

    // Avoid re-copying if it already exists
    if (outFile.exists()) {
        return outFile.absolutePath
    }

    return try {
        context.assets.open(assetFileName).use { inputStream ->
            FileOutputStream(outFile).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }
        outFile.absolutePath
    } catch (e: IOException) {
        e.printStackTrace()
        null
    }
}

class MainActivity : AppCompatActivity(), AssentifySdkCallback, FlowCallBack {
    private lateinit var assentifySdk: AssentifySdk
    private val CAMERA_PERMISSION_REQUEST_CODE = 100

    private lateinit var progressBar: ProgressBar
    private lateinit var config: StartConfig


    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        /** Camera Permission **/
        if (ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {

        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                CAMERA_PERMISSION_REQUEST_CODE
            )
        }

        /** UI **/
        val etApiKey = findViewById<EditText>(R.id.etApiKey)



        etApiKey.setText("QwWzzKOYLkDzCLJ9lENlgvRQ1kmkKDv76KbJ9sPfr9Joxwj2DUuzC7htaZP89RqzgB9i9lHc4IpYOA7g")
        //etApiKey.setText("slyPlwwqBXZx5n4kaUW3H86vw8T9XXmjTddazuC5fPpyaMAJyuLQv81D1rHXrZwyVgTPdiXpFMnvD0Ud8nAw")
        //etApiKey.setText("wzSw2ebGUF1H3mMt7CmjKz8ob5TuEV4UdvKhOUMKy2XcsVnIeKYmqdG5TdgFnaLn3JUXPdS5pUIo3gt2rAhCQ")





        val spLanguage = findViewById<Spinner>(R.id.spLanguage)

        val swEnableDetect = findViewById<SwitchCompat>(R.id.swEnableDetect)
        val swEnableNfc = findViewById<SwitchCompat>(R.id.swEnableNfc)
        val swEnableQr = findViewById<SwitchCompat>(R.id.swEnableQr)
        val swLocalMrzScan = findViewById<SwitchCompat>(R.id.swLocalMrzScan)

        val btnStart = findViewById<Button>(R.id.btnStart)
        val nextFlow = findViewById<Button>(R.id.nextFlow)
        //  nextFlow.visibility = View.GONE
        progressBar = findViewById<ProgressBar>(R.id.progressBar)

        // Languages list for dropdown
        val languages = listOf(
            Language.NON,
            Language.English,
            Language.Arabic,
            Language.Azerbaijani,
            Language.Belarusian,
            Language.Georgian,
            Language.Korean,
            Language.Latvian,
            Language.Lithuanian,
            Language.Punjabi,
            Language.Russian,
            Language.Sanskrit,
            Language.Sindhi,
            Language.Thai,
            Language.Turkish,
            Language.Ukrainian,
            Language.Urdu,
            Language.Uyghur,
        )

        spLanguage.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            languages
        )


        nextFlow.setOnClickListener {
            /* val intent = Intent(this, MainActivity2::class.java)
             startActivity(intent)*/
        }

        btnStart.setOnClickListener {
            val apiKey = etApiKey.text?.toString()?.trim().orEmpty()
            val language = spLanguage.selectedItem?.toString() ?: Language.NON

            config = StartConfig(
                apiKey = apiKey,
                language = language,
                enableDetect = swEnableDetect.isChecked,
                enableNfc = swEnableNfc.isChecked,
                enableQr = swEnableQr.isChecked,
                localMrzScan = swLocalMrzScan.isChecked
            )

            // Validation
            if (config.apiKey.isEmpty()) {
                progressBar.visibility = View.GONE
                Toast.makeText(
                    this,
                    "API key , Tenant Identifier , Interaction Hash are required.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            } else {
                /** File SDK **/
                val path = copyAssetToInternalStorage(applicationContext, "vardFile.json")
                if (path != null) {
                    Log.d("FilePath", "File stored at: $path")
                } else {
                    Log.e("FilePath", "Failed to copy asset")
                }

                /*   RemoteClient.configure(
                       widgetsSocketUrl = "https://ocr-prd.touch.com.lb/orchestrator/",
                       blobStorageUrl = "https://ocr-prd.touch.com.lb/blob/",
                       languageTransformUrl = "https://ocr-prd.touch.com.lb/orchestrator/api/",
                       baseUrlSigning = "https://ocr-prd.touch.com.lb/orchestrator/",
                       baseUrlGateway = "https://ocr-prd.touch.com.lb/orchestrator/"
                   )*/

                /*  RemoteClient.configure(
                       widgetsSocketUrl = "https://ocr-cognitive.touch.com.lb/orchestrator/",
                       blobStorageUrl = "https://ocr-cognitive.touch.com.lb/blob/",
                       languageTransformUrl = "https://ocr-cognitive.touch.com.lb/orchestrator/api/",
                       baseUrlSigning = "https://ocr-cognitive.touch.com.lb/orchestrator/",
                       baseUrlGateway = "https://ocr-cognitive.touch.com.lb/orchestrator/"
                   )*/
                /** INIT SDK **/

                val environmentalConditions = EnvironmentalConditions(
                    enableDetect = config.enableDetect,
                    HoldHandColor ="#d29e00",
                    CountDownNumbersColor = "#d29e00",
                    minRam = 10,
                    flowUiLanguage = UiLanguage.English,
                    faceLivenessRetryCount = 1,
                    activeLivenessCheckCount = 3,
                    activeLiveType = ActiveLiveType.Actions,
                    /*        flowUiLanguage = UiLanguage.English,
                              activeLiveType = ActiveLiveType.BLINK,
                              activeLivenessCheckCount = 1*/
                );
                assentifySdk = AssentifySdk(
                    apiKey = config.apiKey,
                    configFileName =  "Mint",
                    // processJsonConfigFile = path!!,
                    environmentalConditions = environmentalConditions,
                    assentifySdkCallback = this,
                    performActiveLivenessFace = false,
                    context = this,
                );
                showLoader()

            }
            /** END **/
        }
    }


    /** INIT SDK ERROR **/
    override fun onAssentifySdkInitError(message: String) {
        hideLoader()
        Toast.makeText(this, "AssentifySdk Init Error", Toast.LENGTH_SHORT).show()
    }

    /** INIT SDK SUCCESS **/
    override fun onAssentifySdkInitSuccess(configModel: ConfigModel) {
        hideLoader()
        Toast.makeText(this, "AssentifySdk Init Success ${configModel.flowName}", Toast.LENGTH_SHORT).show()
        runOnUiThread {
            /** INIT FLOW **/
            val customProperties: MutableMap<String, String> = mutableMapOf()
            customProperties.put("PhoneNumber", "+96176733111")
            customProperties.put("email", "tariq.alskran@gmail.com")
            customProperties.put("city", "ANSAR")


            val flowEnvironmentalConditions = FlowEnvironmentalConditions(
                backgroundType = BackgroundType.Color,
                /* logoUrl = "https://image2url.com/r2/default/images/1774601396029-0d566673-586b-4d36-9f30-19704f88dba6.png",
                 svgBackgroundImageUrl = "https://image2url.com/r2/default/images/1774603740489-37851385-2e31-402a-9ef2-aa9468e747b4.svg",
                 textColor = "#FFFFFF",
                 secondaryTextColor = "#000000",
                 accentColor = "#E6BF00",

                 backgroundCardColor = "#2C2C2E",
                 backgroundColor = BackgroundStyle.Solid("#2C2C2E"),
                 clickColor = BackgroundStyle.Solid("#E6BF00"),*/




                /**PortalTheme**/
                // backgroundType = BackgroundType.Color,
                //svgBackgroundImageUrl = "https://api.dicebear.com/7.x/shapes/svg?seed=patternA",

                /**Theme 1**/
                  logoUrl = "https://image2url.com/r2/default/images/1769694393603-0afa5733-d9a5-4b0d-9134-868d3a750069.png",
                  textColor = "#000000",
                  accentColor = "#ffc400",
                  secondaryTextColor = "#ffffff",
                  backgroundCardColor = "#f3f4f6",
                  backgroundColor = BackgroundStyle.Solid("#ffffff"),
                  clickColor = BackgroundStyle.Solid("#ffc400"),

                /**Theme 2**/
//               logoUrl = "https://i.postimg.cc/0NVMJBDx/bank-of-beirut-small-logo.png",
//                textColor = "#000000",
//                accentColor = "#138ABE",
//                secondaryTextColor = "#000000",
//                backgroundCardColor = "#D7DEE6",
//                backgroundColor = BackgroundStyle.Solid("#FFFFFF"),
//                clickColor = BackgroundStyle.Solid("138ABE"
//                ),


                extractedDataLanguage = config.language,
                enableNfc = config.enableNfc,
                enableQr = config.enableQr,
                blockLoaderCustomProperties = customProperties,
                showCountDown = true,

                stepperType = StepperType.Normal,
                rangeStart = 30,
                rangeEnd = 90,

                validationStyle = ValidationStyle.Asterisk,
                //stepperTitleColor = "#FFCC00",
                howToCapturePassportVideo = "",// https://lorem.video/720p
                howToCaptureIDVideo = "",
                howToCaptureFaceVideo = "",
                clickFontWeight = ClickFontWeight.Bold,
                hideBlockLoader = false,
                hideWrapUp = false,
                localMrzScan = config.localMrzScan,
                //faceAcceptanceRate = 1




            );

            assentifySdk.clearFlow(this@MainActivity,)
            assentifySdk.startFlow(
                this@MainActivity,
                flowCallback = this,
                flowEnvironmentalConditions = flowEnvironmentalConditions
            )
            /** END **/
        }
    }

    /** Step Completed **/
    override fun onStepCompleted(stepModel: FlowCompletedModel) {
        Log.e("onStepCompleted", stepModel.stepData.toString())
        Log.e("onStepCompleted", stepModel.submitRequestModel?.stepId.toString())
        Log.e("onStepCompleted", stepModel.submitRequestModel?.stepDefinition.toString())
        Log.e("onStepCompleted", stepModel.submitRequestModel?.extractedInformation.toString())
    }


    /** FLOW Completed **/
    override fun onFlowCompleted(flowData: List<FlowCompletedModel>) {
        val x = flowData;
        flowData.forEach {
            Log.e("onFlowCompleted", it.stepData.toString())
            Log.e("onFlowCompleted", it.submitRequestModel?.extractedInformation.toString())

        }
        Toast.makeText(this, "Flow Completed", Toast.LENGTH_SHORT).show()
    }

    /** UI **/
    private fun showLoader() {
        progressBar.visibility = View.VISIBLE
    }

    private fun hideLoader() {
        progressBar.visibility = View.GONE
    }

}