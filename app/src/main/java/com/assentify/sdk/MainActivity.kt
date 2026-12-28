package com.assentify.sdk


import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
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
import com.assentify.sdk.RemoteClient.RemoteClient
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class StartConfig(
    val apiKey: String,
    val language: String,
    val enableNfc: Boolean,
    val localMrzScan: Boolean
)

/** The first entry is the default selection in the dropdown **/
enum class AppEnvironment(
    private val label: String,
    val widgetsSocketUrl: String,
    val baseUrlSigning: String,
    val baseUrlGateway: String,
    val blobStorageUrl: String,
    val languageTransformUrl: String
) {
    PROD(
        label = "Prod",
        widgetsSocketUrl = "https://widgets.socket.assentify.com/",
        baseUrlSigning = "https://signme.assentify.com/api/",
        baseUrlGateway = "https://api.gateway.assentify.com/webapi/",
        blobStorageUrl = "https://blob.assentify.com/",
        languageTransformUrl = "https://widgets.socket.assentify.com/api/"
    ),
    STAGE(
        label = "Stage",
        widgetsSocketUrl = "https://widgets.socket.assentify-stg.com/",
        baseUrlSigning = "https://signme.assentify-stg.com/api/",
        baseUrlGateway = "https://api.gateway.assentify-stg.com/webapi/",
        blobStorageUrl = "https://blob.assentify-stg.com/",
        languageTransformUrl = "https://widgets.socket.assentify-stg.com/api/"
    ),
    QA(
        label = "QA",
        widgetsSocketUrl = "https://qa.widgets.socket.assentify.com/",
        baseUrlSigning = "https://qa.signme.assentify.com/api/",
        baseUrlGateway = "https://qa.api.gateway.assentify.com/webapi/",
        blobStorageUrl = "https://qa.blob.assentify.com/",
        languageTransformUrl = "https://qa.widgets.socket.assentify.com/api/"
    );

    override fun toString() = label
}

/** Copies the picked file into internal storage, because the SDK needs a real file path **/
fun copyUriToInternalStorage(context: Context, uri: Uri, outFileName: String): String? {
    val outFile = File(context.filesDir, outFileName)
    return try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        inputStream.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        outFile.absolutePath
    } catch (e: IOException) {
        Log.e("FilePath", "Failed to copy picked file", e)
        null
    } catch (e: SecurityException) {
        Log.e("FilePath", "No access to picked file", e)
        null
    }
}

@SuppressLint("SetTextI18n")
class MainActivity : AppCompatActivity(), AssentifySdkCallback, FlowCallBack {
    private lateinit var assentifySdk: AssentifySdk
    private val CAMERA_PERMISSION_REQUEST_CODE = 100

    private lateinit var progressBar: ProgressBar
    private lateinit var config: StartConfig
    private lateinit var btnChooseFile: Button

    /** Path of the uploaded config file, null until one is picked **/
    private var uploadedConfigPath: String? = null

    private val pickConfigFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            // null = user closed the picker, keep the previous file
            if (uri != null) onConfigFilePicked(uri)
        }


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


        /** TODO APK **/
       // etApiKey.setText("Nyrgp1NSQ0xY5gpvyz0EG6hhu8x1TpN9sRDVlKelq8ei49bV07KTYDcaWUsUL7Dqalpa3pxBOX211Ase9JDg")





        val spLanguage = findViewById<Spinner>(R.id.spLanguage)

        val spEnvironment = findViewById<Spinner>(R.id.spEnvironment)
        btnChooseFile = findViewById(R.id.btnChooseFile)

        val swEnableNfc = findViewById<SwitchCompat>(R.id.swEnableNfc)
        val swLocalMrzScan = findViewById<SwitchCompat>(R.id.swLocalMrzScan)

        val btnStart = findViewById<Button>(R.id.btnStart)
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

        // Environment dropdown (default: Prod)
        spEnvironment.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            AppEnvironment.values()
        )

        btnChooseFile.setOnClickListener {
            // Many file managers don't report .json as application/json, so allow all types
            pickConfigFile.launch(arrayOf("*/*"))
        }



        btnStart.setOnClickListener {
            val apiKey = etApiKey.text?.toString()?.trim().orEmpty()
            val language = spLanguage.selectedItem?.toString() ?: Language.NON
            val environment = spEnvironment.selectedItem as AppEnvironment
            val uploadedPath = uploadedConfigPath

            config = StartConfig(
                apiKey = apiKey,
                language = language,
                enableNfc = swEnableNfc.isChecked,
                localMrzScan = swLocalMrzScan.isChecked
            )

            // Validation
            if (config.apiKey.isEmpty()) {
                progressBar.visibility = View.GONE
                Toast.makeText(
                    this,
                    "API key ",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            /** TODO APK **/
            else if (uploadedPath == null) {
                Toast.makeText(this, "Please choose a config file.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            else {
                /** Environment URLs, must be set before the SDK init **/
                RemoteClient.configure(
                    widgetsSocketUrl = environment.widgetsSocketUrl,
                    blobStorageUrl = environment.blobStorageUrl,
                    languageTransformUrl = environment.languageTransformUrl,
                    baseUrlSigning = environment.baseUrlSigning,
                    baseUrlGateway = environment.baseUrlGateway
                )

                /** INIT SDK **/

                val environmentalConditions = EnvironmentalConditions(
                    enableDetect = false,
                    HoldHandColor ="#d29e00",
                    CountDownNumbersColor = "#d29e00",
                    minRam = 1,
                    flowUiLanguage = UiLanguage.English,
                    faceLivenessRetryCount = 1,
                    activeLivenessCheckCount = 3,
                    activeLiveType = ActiveLiveType.Actions,
                    /*        flowUiLanguage = UiLanguage.English,
                              activeLiveType = ActiveLiveType.BLINK,
                              activeLivenessCheckCount = 1*/
                );
                /** TODO APK **/
                clearAppData(keepFile = File(uploadedPath))

                /** TODO APK **/
                assentifySdk = AssentifySdk(
                   // configFileName = "Signature",
                   processJsonConfigFile = uploadedPath,
                    apiKey = config.apiKey,
                    environmentalConditions = environmentalConditions,
                    assentifySdkCallback = this,
                    performActiveLivenessFace = false,
                    context = this,
                )
                showLoader()

            }
            /** END **/
        }
    }


    /** Clears all the app's saved data without closing the app **/
    private fun clearAppData(keepFile: File) {
        // SharedPreferences: clear by API, deleting the xml leaves the old values in memory
        File(applicationInfo.dataDir, "shared_prefs").listFiles()
            ?.filter { it.extension == "xml" }
            ?.forEach { file ->
                getSharedPreferences(file.nameWithoutExtension, Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }

        // Databases
        databaseList().forEach { deleteDatabase(it) }

        // WebView cookies and storage
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()

        // Files and cache, internal and external
        val dirs = listOf(filesDir, cacheDir, codeCacheDir) +
                getExternalFilesDirs(null).filterNotNull() +
                externalCacheDirs.filterNotNull()
        dirs.forEach { dir ->
            dir.listFiles()
                ?.filter { it.absolutePath != keepFile.absolutePath }
                ?.forEach { it.deleteRecursively() }
        }
    }

    /** Config file picked from the device **/
    private fun onConfigFilePicked(uri: Uri) {
        uploadedConfigPath = copyUriToInternalStorage(applicationContext, uri, "uploaded_config.json")
        if (uploadedConfigPath == null) {
            btnChooseFile.text = "Choose file"
            Toast.makeText(this, "Could not read the file", Toast.LENGTH_SHORT).show()
        } else {
            btnChooseFile.text = getDisplayName(uri) ?: "File selected"
        }
    }

    private fun getDisplayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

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

            customProperties.put("first_name", "first_nameSDK");
            customProperties.put("last_name", "last_nameSDK");
            customProperties.put("Time Started", "Time StartedSDK");
            customProperties.put("bank_name", "bank_nameSDK");
            customProperties.put("full_name", "full_nameSDK");
            customProperties.put("date", "dateSDK");
            customProperties.put("loan_type", "loan_typeSDK");
            customProperties.put("application_type", "application_typeSDK");
            customProperties.put("has_guarantor", "has_guarantorSDK");
            customProperties.put("co_applicant_name", "co_applicant_nameSDK");
            customProperties.put("salary", "salarySDK");
            customProperties.put("tenure_months", "tenure_monthsSDK");
            customProperties.put("purpose_of_loan", "purpose_of_loanSDK");
            customProperties.put("advance_amount", "advance_amountSDK");
            customProperties.put("salary_payment_date", "salary_payment_dateSDK");
            customProperties.put("car_brand", "car_brandSDK");
            customProperties.put("car_model", "car_modelSDK");
            customProperties.put("car_year", "car_yearSDK");
            customProperties.put("car_price", "car_priceSDK");
            customProperties.put("down_payment", "down_paymentSDK");
            customProperties.put("car_insurance", "car_insuranceSDK");
            customProperties.put("yearly_insurance_premium", "yearly_insurance_premiumSDK");
            customProperties.put("dealer_name", "dealer_nameSDK");
            customProperties.put("dealer_address", "dealer_addressSDK");
            customProperties.put("salesperson_name", "salesperson_nameSDK");
            customProperties.put("salesperson_phone", "salesperson_phoneSDK");
            customProperties.put("fill_car_details", "fill_car_detailsSDK");
            customProperties.put("spec_sheet_attached", "spec_sheet_attachedSDK");
            customProperties.put("last_name", "last_nameSDK");
            customProperties.put("fathers_name", "fathers_nameSDK");
            customProperties.put("mothers_name", "mothers_nameSDK");
            customProperties.put("date_of_birth", "date_of_birthSDK");
            customProperties.put("place_of_birth", "place_of_birthSDK");
            customProperties.put("gender", "genderSDK");
            customProperties.put("marital_status", "marital_statusSDK");
            customProperties.put("nationality", "nationalitySDK");
            customProperties.put("other_nationality", "other_nationalitySDK");
            customProperties.put("spouse_name", "spouse_nameSDK");
            customProperties.put("id_document_number", "id_document_numberSDK");
            customProperties.put("passport", "passportSDK");
            customProperties.put("passport_expiry_date", "passport_expiry_dateSDK");
            customProperties.put("applicant_phone_number", "applicant_phone_numberSDK");
            customProperties.put("civil_register_number", "civil_register_numberSDK");
            customProperties.put("civil_register_place", "civil_register_placeSDK");
            customProperties.put("applicant_email_address", "tariq.alskran@gmail.com");
            customProperties.put("address_country_of_residence", "address_country_of_residenceSDK");
            customProperties.put("address_city", "address_citySDK");
            customProperties.put("address_street", "address_streetSDK");
            customProperties.put("address_building", "address_buildingSDK");
            customProperties.put("address_floor", "address_floorSDK");
            customProperties.put("address_zip_code", "address_zip_codeSDK");
            customProperties.put("employee_status", "employee_statusSDK");
            customProperties.put("employee_profession", "employee_professionSDK");
            customProperties.put("employee_industry", "employee_industrySDK");
            customProperties.put("employer_name", "employer_nameSDK");
            customProperties.put("employer_jobtitle", "employer_jobtitleSDK");
            customProperties.put("employment_date", "employment_dateSDK");
            customProperties.put("employer_yearly_income", "employer_yearly_incomeSDK");
            customProperties.put("employer_other_income_source", "employer_other_income_sourceSDK");
            customProperties.put("tax_id", "tax_idSDK");
            customProperties.put("tax_country", "tax_countrySDK");
            customProperties.put("employer_country", "employer_countrySDK");
            customProperties.put("employer_address", "employer_addressSDK");
            customProperties.put("employer_country_code", "employer_country_codeSDK");
            customProperties.put("employer_phone", "employer_phoneSDK");
            customProperties.put("monthly_obligations", "monthly_obligationsSDK");
            customProperties.put("monthly_loan_installment", "monthly_loan_installmentSDK");
            customProperties.put("credit_card_balance", "credit_card_balanceSDK");
            customProperties.put("monthly_rent", "monthly_rentSDK");
            customProperties.put("nbr_of_dependants", "nbr_of_dependantsSDK");
            customProperties.put("guarantor_name", "guarantor_nameSDK");
            customProperties.put("guarantor_relationship", "guarantor_relationshipSDK");
            customProperties.put("guarantor_monthly_income", "guarantor_monthly_incomeSDK");
            customProperties.put("bank_name", "bank_nameSDK");
            customProperties.put("iban_number", "iban_numberSDK");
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
                /*                logoUrl = "https://image2url.com/r2/default/images/1769694393603-0afa5733-d9a5-4b0d-9134-868d3a750069.png",
                                textColor = "#000000",
                                accentColor = "#ffc400",
                                secondaryTextColor = "#ffffff",
                                backgroundCardColor = "#f3f4f6",
                                backgroundColor = BackgroundStyle.Solid("#ffffff"),
                                clickColor = BackgroundStyle.Solid("#ffc400"),*/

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
                enableQr = true,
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