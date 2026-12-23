package com.assentify.sdk.Flow.ContextAwareStep

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.text.Html
import android.util.Base64
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.assentify.sdk.AssentifySdkObject
import com.assentify.sdk.CheckEnvironment.ContextAwareSigning
import com.assentify.sdk.ConfigModelObject
import com.assentify.sdk.ContextAware.ContextAwareSigningCallback
import com.assentify.sdk.Core.Constants.StepperType
import com.assentify.sdk.Core.Constants.getCurrentDateTimeForTracking
import com.assentify.sdk.Core.Constants.toBrush
import com.assentify.sdk.CreateUserDocumentObject
import com.assentify.sdk.Flow.BlockLoader.BaseTheme
import com.assentify.sdk.Flow.FlowController.FlowController
import com.assentify.sdk.Flow.FlowController.InterFont
import com.assentify.sdk.Flow.FlowController.flowStrings
import com.assentify.sdk.Flow.ReusableComposable.BaseBackgroundContainer
import com.assentify.sdk.Flow.ReusableComposable.BaseClick
import com.assentify.sdk.Flow.ReusableComposable.Events.ContextAwareStepEventTypes
import com.assentify.sdk.Flow.ReusableComposable.LogoSvgUrl
import com.assentify.sdk.Flow.ReusableComposable.PdfViewerFromBase64
import com.assentify.sdk.Flow.ReusableComposable.PdfViewerFromUrl
import com.assentify.sdk.Flow.ReusableComposable.ProgressStepper.ProgressStepper
import com.assentify.sdk.Flow.ReusableComposable.SignaturePad
import com.assentify.sdk.Flow.ReusableComposable.startPdfDownload
import com.assentify.sdk.FlowEnvironmentalConditionsObject
import com.assentify.sdk.RemoteClient.Models.ContextAwareSigningModel
import com.assentify.sdk.RemoteClient.Models.CreateUserDocumentResponseModel
import com.assentify.sdk.RemoteClient.Models.SignatureResponseModel
import com.assentify.sdk.RemoteClient.Models.TokensMappings
import com.assentify.sdk.RemoteClient.Models.VerifyOtpRequestOtpModel
import com.assentify.sdk.SignatureResponseObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.File

enum class OtpChannelEnum(val value: Int) {
    SMS(1),
    WHATSAPP(2),
    BOTH(3),
    EMAIL(4);

    val displayName: String
        get() = when (this) {
            SMS -> "Sms"
            WHATSAPP -> "WhatsApp"
            BOTH -> "Both"
            EMAIL -> "Email"
        }

    companion object {
        fun from(value: Int): OtpChannelEnum? {
            return entries.firstOrNull { it.value == value }
        }
    }
}

data class SelectedTemplatesTokens(
    val templateId: Int,
    val templateName: String,
    val documentTokens: List<TokensMappings>,
)

data class DocumentWithTokensModel(
    val templateId: Int,
    val createUserDocumentResponseModel: CreateUserDocumentResponseModel,
)

data class DocumentWithTokensAndSinged(
    val templateId: Int,
    val signatureResponseModel: SignatureResponseModel,
)

/** Review state of one document: NOT_OPENED → OPENED (viewer shown) → REVIEWED (scrolled to the end). */
enum class DocumentReviewStatus { NOT_OPENED, OPENED, REVIEWED }

class MultipleFilesContextAwareStepActivity : FragmentActivity(), ContextAwareSigningCallback {

    private var contextAwareStepEventTypes =
        mutableStateOf<String>(ContextAwareStepEventTypes.onSend)
    private var contextAwareSigningObject = mutableStateOf<ContextAwareSigningModel?>(null)
    private var currentTemplateId = mutableStateOf<Int?>(null)
    private var clickLoading = mutableStateOf(false)
    private var errorMessage = mutableStateOf<String?>(null)

    private var selectedTemplates = mutableStateListOf<SelectedTemplatesTokens>()
    private var documentWithTokensObject = mutableStateListOf<DocumentWithTokensModel?>()
    private var documentWithTokensAndSinged = mutableStateListOf<DocumentWithTokensAndSinged?>()
    private val documentStatus = mutableStateMapOf<Int, DocumentReviewStatus>()
    private val documentPageCounts = mutableStateMapOf<Int, Int>()

    /** Documents sent for signing that are still waiting for a response (FIFO). */
    var approvedDocumentsObject = mutableStateListOf<DocumentWithTokensModel?>()
    var checked = mutableStateOf<Boolean?>(false)

    private var signatureObject = mutableStateOf<String?>(null)
    private var signaturesInFlight = 0

    private lateinit var contextAwareSigning: ContextAwareSigning
    private var timeStarted = getCurrentDateTimeForTracking()
    private lateinit var localContext: Context

    val assentifySdk = AssentifySdkObject.getAssentifySdkObject()
    private var isNavigating = false
    override fun onResume() {
        super.onResume()
        isNavigating = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val currentStep = FlowController.getCurrentStep()
        FlowController.trackProgress(
            currentStep = currentStep!!,
            response = null,
            inputData = FlowController.outputPropertiesToMap(currentStep.stepDefinition!!.outputProperties),
            status = "InProgress"
        )

        val defaultTitle = ConfigModelObject.getConfigModelObject()
            ?.stepDefinitions
            ?.find { it.stepId == currentStep.stepDefinition!!.stepId }
            ?.customization?.header
            ?: ""

        contextAwareSigning = assentifySdk.startContextAwareSigning(
            this,
            FlowController.getCurrentStep()!!.stepDefinition!!.stepId,
            this
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                FlowController.backClick(this@MultipleFilesContextAwareStepActivity)
            }
        })

        setContent {
            localContext = LocalContext.current
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MultipleFilesContextAwareStepScreen(
                        onBack = { onBackPressedDispatcher.onBackPressed() },
                        onNext = {
                            if (!isNavigating) {
                                isNavigating = true
                                FlowController.makeCurrentStepDone(signedOutputs(), timeStarted)
                                FlowController.naveToNextStep(this)
                            }
                        },
                        onOpenDocument = { openDocument(it) },
                        onSignAll = { signature, otpModel -> signAll(signature, otpModel) },
                        onDownloadAll = { downloadAll() },
                        onDismissError = { errorMessage.value = null },
                        defaultTitle = defaultTitle,
                        clickLoading = clickLoading.value,
                        errorMessage = errorMessage.value,
                        eventTypes = contextAwareStepEventTypes.value,
                        contextAwareSigningObject = contextAwareSigningObject.value,
                        selectedTemplates = selectedTemplates,
                        documentWithTokensObject = documentWithTokensObject,
                        documentWithTokensAndSinged = documentWithTokensAndSinged,
                        documentStatus = documentStatus,
                        documentPageCounts = documentPageCounts,
                        initChecked = checked.value == true
                    )
                }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, MultipleFilesContextAwareStepActivity::class.java)
            context.startActivity(intent)
        }
    }

    // ---------------------------------------------------------------- actions

    /** Step 2: fill the tokens and create the document instance (only once per template). */
    private fun openDocument(template: SelectedTemplatesTokens) {
        if (documentWithTokensObject.any { it?.templateId == template.templateId }) return
        if (clickLoading.value) return
        errorMessage.value = null
        clickLoading.value = true
        val tokenValues = mutableMapOf<String, String>()
        template.documentTokens.forEach { token ->
            tokenValues[token.tokenId.toString()] = getValueByKey(token.sourceKey)
        }
        currentTemplateId.value = template.templateId
        contextAwareSigning.createUserDocumentInstance(template.templateId, tokenValues)
    }

    /** Steps 4–5: one signature (and one OTP, if enabled) sent for every document in parallel. */
    private fun signAll(signature: String, verifyOtpRequestOtpModel: VerifyOtpRequestOtpModel?) {
        val data = contextAwareSigningObject.value?.data ?: return
        val toSign = documentWithTokensObject
            .filterNotNull()
            .filter { doc -> documentWithTokensAndSinged.none { it?.templateId == doc.templateId } }
        if (toSign.isEmpty()) return

        errorMessage.value = null
        clickLoading.value = true
        signatureObject.value = signature
        approvedDocumentsObject.clear()
        approvedDocumentsObject.addAll(toSign)
        signaturesInFlight = toSign.size

        val autoGeneratedValues = getValuesByKeys(data.autoGeneratedSignatureValues)
        val faceImage = getFaceImage(data.faceImageSource!!)

        toSign.forEach { doc ->
            contextAwareSigning.signature(
                doc.createUserDocumentResponseModel.templateInstanceId,
                doc.createUserDocumentResponseModel.documentId,
                signature,
                verifyOtpRequestOtpModel,
                autoGeneratedValues,
                data.enableSignatureVisualVerifier,
                faceImage
            )
        }
    }

    /** Step 6. */
    private fun downloadAll() {
        documentWithTokensAndSinged.filterNotNull().forEach { signed ->
            startPdfDownload(
                context = this,
                url = signed.signatureResponseModel.signedDocumentUri,
                fileName = signedFileName(signed.templateId)
            )
        }
    }

    private fun signedFileName(templateId: Int): String {
        if (selectedTemplates.size <= 1) return "SignedDocument.pdf"
        val index = selectedTemplates.indexOfFirst { it.templateId == templateId }
        return "SignedDocument_${index + 1}.pdf"
    }

    private fun signedOutputs(): Map<String, String> {
        val extractedInformation = mutableMapOf<String, String>()
        for (outputProperty in FlowController.getCurrentStep()!!.stepDefinition!!.outputProperties) {
            if (outputProperty.key.contains("OnBoardMe_ContextAwareSigning_DocumentURL")) {
                extractedInformation[outputProperty.key] =
                    documentWithTokensAndSinged.firstOrNull()?.signatureResponseModel?.signedDocumentUri ?: ""
            }
        }
        return extractedInformation
    }

    private fun totalDocuments(): Int =
        contextAwareSigningObject.value?.data?.selectedTemplates?.size ?: selectedTemplates.size

    /**
     * The callback does not say which document a response belongs to, so responses are matched
     * in the order the requests were sent. If SignatureResponseModel carries a documentId /
     * templateInstanceId, match on that here instead.
     */
    private fun takePendingDocument(): DocumentWithTokensModel? =
        approvedDocumentsObject.removeFirstOrNull()

    private fun storeSignedDocument(templateId: Int, signatureResponseModel: SignatureResponseModel) {
        if (documentWithTokensAndSinged.any { it?.templateId == templateId }) return
        documentWithTokensAndSinged.add(DocumentWithTokensAndSinged(templateId, signatureResponseModel))
        if (contextAwareSigningObject.value?.data?.autoDownload == true) {
            startPdfDownload(
                context = this,
                url = signatureResponseModel.signedDocumentUri,
                fileName = signedFileName(templateId)
            )
        }
    }

    private fun finishSigningRoundIfDone() {
        val total = totalDocuments()
        if (total > 0 && documentWithTokensAndSinged.size >= total) {
            signaturesInFlight = 0
            errorMessage.value = null
            contextAwareStepEventTypes.value = ContextAwareStepEventTypes.onSignature
            clickLoading.value = false
            FlowController.trackProgress(
                currentStep = FlowController.getCurrentStep()!!,
                response = "Completed",
                inputData = signedOutputs(),
                status = "InProgress"
            )
        } else if (signaturesInFlight == 0) {
            clickLoading.value = false
        }
    }

    // ---------------------------------------------------------------- data helpers

    private fun getValueByKey(key: String): String {
        val doneList = FlowController.getAllDoneSteps()
        doneList.forEach { step ->
            for (info in step.submitRequestModel!!.extractedInformation) {
                if (info.key == key) {
                    return info.value
                }
            }
        }
        return ""
    }

    // ---------------------------------------------------------------- callbacks

    override fun onHasTokens(
        templateId: Int,
        documentTokens: List<TokensMappings>,
        contextAwareSigningModel: ContextAwareSigningModel?
    ) {
        contextAwareSigningObject.value = contextAwareSigningModel
        selectedTemplates.add(
            SelectedTemplatesTokens(
                templateId = templateId,
                templateName = flowStrings().agreementTitle,
                documentTokens = documentTokens
            )
        )
        documentStatus.putIfAbsent(templateId, DocumentReviewStatus.NOT_OPENED)

        if (contextAwareSigningObject.value?.data?.selectedTemplates?.size == selectedTemplates.size) {
            contextAwareStepEventTypes.value = ContextAwareStepEventTypes.onTokensComplete
        }
    }

    /** Restore path kept for compatibility (single stored document per step). */
    fun buildOnCreateUserDocumentInstance(userDocumentResponseModel: CreateUserDocumentResponseModel) {
        checked.value = true
        val templateId = selectedTemplates.firstOrNull()?.templateId ?: return
        if (documentWithTokensObject.none { it?.templateId == templateId }) {
            documentWithTokensObject.add(DocumentWithTokensModel(templateId, userDocumentResponseModel))
        }
        documentStatus[templateId] = DocumentReviewStatus.REVIEWED
        contextAwareStepEventTypes.value = ContextAwareStepEventTypes.onTokensComplete

        SignatureResponseObject
            .get(stepId = FlowController.getCurrentStep()?.stepDefinition?.stepId ?: return)
            ?.let { buildOnSignature(it) }
    }

    /** Restore path kept for compatibility. */
    fun buildOnSignature(signatureResponseModel: SignatureResponseModel) {
        val first = documentWithTokensObject.firstOrNull() ?: return
        storeSignedDocument(first.templateId, signatureResponseModel)
        finishSigningRoundIfDone()
    }

    override fun onCreateUserDocumentInstance(userDocumentResponseModel: CreateUserDocumentResponseModel) {
        CreateUserDocumentObject.set(
            userDocumentResponseModel,
            FlowController.getCurrentStep()?.stepDefinition?.stepId!!
        )
        val templateId = currentTemplateId.value
        if (templateId != null && documentWithTokensObject.none { it?.templateId == templateId }) {
            documentWithTokensObject.add(DocumentWithTokensModel(templateId, userDocumentResponseModel))
        }
        currentTemplateId.value = null
        contextAwareStepEventTypes.value = ContextAwareStepEventTypes.onTokensComplete
        clickLoading.value = false
    }

    override fun onSignature(signatureResponseModel: SignatureResponseModel) {
        SignatureResponseObject.set(
            signatureResponseModel,
            FlowController.getCurrentStep()?.stepDefinition?.stepId!!
        )
        signaturesInFlight = (signaturesInFlight - 1).coerceAtLeast(0)
        takePendingDocument()?.let { storeSignedDocument(it.templateId, signatureResponseModel) }
        finishSigningRoundIfDone()
    }

    override fun onError(message: String) {
        when {
            signaturesInFlight > 0 -> {
                // One of the parallel signatures failed; wait for the rest, then let the user retry.
                signaturesInFlight--
                takePendingDocument()
                errorMessage.value = flowStrings().somethingWentWrong
                finishSigningRoundIfDone()
            }

            contextAwareStepEventTypes.value == ContextAwareStepEventTypes.onTokensComplete -> {
                // Creating a document instance failed; stay on the screen so the user can retry.
                currentTemplateId.value = null
                errorMessage.value = flowStrings().somethingWentWrong
                clickLoading.value = false
            }

            else -> {
                contextAwareStepEventTypes.value = ContextAwareStepEventTypes.onError
                clickLoading.value = false
            }
        }
    }
}

// ============================================================================ SCREEN

private sealed interface SigningScreen {
    object Documents : SigningScreen
    data class Review(val templateId: Int) : SigningScreen
    object Consent : SigningScreen
    data class ViewSigned(val templateId: Int) : SigningScreen
}

private fun accentColor(): Color = Color(android.graphics.Color.parseColor(BaseTheme.BaseAccentColor))

@SuppressLint("MutableCollectionMutableState")
@Composable
fun MultipleFilesContextAwareStepScreen(
    clickLoading: Boolean,
    initChecked: Boolean,
    defaultTitle: String = "",
    errorMessage: String? = null,
    onBack: () -> Unit = {},
    onNext: () -> Unit = {},
    onOpenDocument: (SelectedTemplatesTokens) -> Unit = {},
    onSignAll: (String, VerifyOtpRequestOtpModel?) -> Unit = { _, _ -> },
    onDownloadAll: () -> Unit = {},
    onDismissError: () -> Unit = {},
    eventTypes: String,
    contextAwareSigningObject: ContextAwareSigningModel?,
    selectedTemplates: List<SelectedTemplatesTokens>,
    documentWithTokensObject: List<DocumentWithTokensModel?>,
    documentWithTokensAndSinged: List<DocumentWithTokensAndSinged?>,
    documentStatus: SnapshotStateMap<Int, DocumentReviewStatus>,
    documentPageCounts: SnapshotStateMap<Int, Int>,
) {
    val s = flowStrings()
    var screen by remember { mutableStateOf<SigningScreen>(SigningScreen.Documents) }
    var checked by remember { mutableStateOf(initChecked) }
    var signatureB64 by remember { mutableStateOf<String?>("") }

    // ---------------- OTP + signature board (logic unchanged) ----------------
    val enableOtp = contextAwareSigningObject?.data?.enableOtp == true
    val otpInputType = contextAwareSigningObject?.data?.otpInputType
    val enableDigitalSignature = contextAwareSigningObject?.data?.hideSignatureBoard == false

    var otpValue by remember { mutableStateOf("") }
    var isOtpValidated by remember { mutableStateOf(false) }
    var verifyOtpRequestOtpModel by remember { mutableStateOf<VerifyOtpRequestOtpModel?>(null) }

    val canSignBase = if (enableOtp) {
        if (enableDigitalSignature) {
            isOtpValidated && !signatureB64.isNullOrEmpty()
        } else {
            isOtpValidated
        }
    } else {
        if (enableDigitalSignature) {
            !signatureB64.isNullOrEmpty()
        } else {
            true
        }
    }
    val canSign = canSignBase && checked

    // ---------------- derived state ----------------
    val total = selectedTemplates.size
    val isSingle = total == 1
    val allSigned = eventTypes == ContextAwareStepEventTypes.onSignature
    val allReviewed = total > 0 && selectedTemplates.all {
        documentStatus[it.templateId] == DocumentReviewStatus.REVIEWED
    }
    val nameOf: (Int, SelectedTemplatesTokens) -> String = { index, t ->
        if (total > 1) "${t.templateName} ${index + 1}" else t.templateName
    }

    LaunchedEffect(allSigned) {
        if (allSigned) screen = SigningScreen.Documents
    }

    val backToList = screen != SigningScreen.Documents && !(screen == SigningScreen.Consent && clickLoading)
    BackHandler(enabled = backToList) { screen = SigningScreen.Documents }

    BaseBackgroundContainer(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ---------------- HEADER (fixed) ----------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (BaseTheme.StepperType == StepperType.Normal) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            if (backToList) screen = SigningScreen.Documents else onBack()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = BaseTheme.BaseTextColor,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(BaseTheme.BaseLogo)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Logo",
                            modifier = Modifier
                                .size(40.dp)
                                .align(Alignment.CenterVertically),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.size(48.dp))
                    }
                }

                Spacer(Modifier.height(10.dp))

                ProgressStepper(
                    onBack = { onBack() },
                    normalModifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    percentageBased = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 0.dp)
                        .padding(top = 20.dp)
                )
            }

            // ---------------- SCROLLABLE AREA ----------------
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val viewportHeight = maxHeight

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewportHeight),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // ---------------- MAIN CONTENT ----------------
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(30.dp))

                            when (eventTypes) {
                                ContextAwareStepEventTypes.onSend -> CenteredLoader()

                                ContextAwareStepEventTypes.onError -> Text(
                                    text = s.somethingWentWrong,
                                    color = BaseTheme.BaseTextColor,
                                    fontFamily = InterFont,
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 25.dp)
                                )

                                else -> when (val current = screen) {
                                    SigningScreen.Documents -> if (allSigned) {
                                        // ---------- 4. SIGNED ----------
                                        SimpleStepHeader(
                                            title = if (isSingle) s.signing.documentSigned
                                            else String.format(s.signing.documentsSigned, total),
                                            subtitle = if (isSingle) s.signing.documentSealed
                                            else s.signing.eachSealedSeparately
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        Column(Modifier.padding(horizontal = 25.dp)) {
                                            selectedTemplates.forEachIndexed { index, t ->
                                                val signed = documentWithTokensAndSinged
                                                    .any { it?.templateId == t.templateId }
                                                SigningDocumentRow(
                                                    title = nameOf(index, t),
                                                    chipLabel = if (signed) s.signing.statusSigned else s.signing.statusReviewed,
                                                    chipColor = BaseTheme.BaseGreenColor,
                                                    trailing = s.signing.view,
                                                    trailingColor = accentColor(),
                                                    onClick = {
                                                        if (signed) screen = SigningScreen.ViewSigned(t.templateId)
                                                    }
                                                )
                                            }
                                        }
                                    } else {
                                        // ---------- 1. DOCUMENT LIST ----------
                                        DocumentsHeader(
                                            contextAwareSigningObject = contextAwareSigningObject,
                                            defaultTitle = defaultTitle.ifEmpty { s.signing.documentsToSign },
                                            fallbackSubtitle = if (isSingle) s.signing.reviewAndSignDocument
                                            else String.format(s.signing.signDocumentsOnce, total)
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        Column(Modifier.padding(horizontal = 25.dp)) {
                                            selectedTemplates.forEachIndexed { index, t ->
                                                val status = documentStatus[t.templateId]
                                                    ?: DocumentReviewStatus.NOT_OPENED
                                                val (label, color) = when (status) {
                                                    DocumentReviewStatus.NOT_OPENED ->
                                                        s.signing.statusNotOpened to BaseTheme.BaseTextColor.copy(alpha = 0.55f)
                                                    DocumentReviewStatus.OPENED ->
                                                        s.signing.statusOpened to accentColor()
                                                    DocumentReviewStatus.REVIEWED ->
                                                        s.signing.statusReviewed to BaseTheme.BaseGreenColor
                                                }
                                                SigningDocumentRow(
                                                    title = nameOf(index, t),
                                                    chipLabel = label,
                                                    chipColor = color,
                                                    trailing = documentPageCounts[t.templateId]
                                                        ?.let { String.format(s.signing.pagesCount, it) },
                                                    trailingColor = BaseTheme.BaseTextColor.copy(alpha = 0.6f),
                                                    onClick = { screen = SigningScreen.Review(t.templateId) }
                                                )
                                            }
                                        }
                                    }

                                    // ---------- 2. REVIEW ----------
                                    is SigningScreen.Review -> {
                                        val index = selectedTemplates.indexOfFirst { it.templateId == current.templateId }
                                        val template = selectedTemplates.getOrNull(index)
                                        val document = documentWithTokensObject
                                            .find { it?.templateId == current.templateId }
                                            ?.createUserDocumentResponseModel

                                        // Fill the tokens + create the instance the first time it is opened
                                        LaunchedEffect(current.templateId, document == null, clickLoading, errorMessage) {
                                            if (template != null && document == null && !clickLoading && errorMessage == null) {
                                                onOpenDocument(template)
                                            }
                                        }
                                        LaunchedEffect(current.templateId, document != null) {
                                            if (document != null &&
                                                documentStatus[current.templateId] != DocumentReviewStatus.REVIEWED
                                            ) {
                                                documentStatus[current.templateId] = DocumentReviewStatus.OPENED
                                            }
                                        }

                                        var pageInfo by remember(current.templateId) { mutableStateOf(0 to 0) }

                                        SimpleStepHeader(
                                            title = template?.let { nameOf(index, it) } ?: "",
                                            subtitle = if (isSingle) null
                                            else String.format(s.signing.documentXOfY, index + 1, total)
                                        )
                                        Spacer(Modifier.height(16.dp))

                                        val viewerHeight =
                                            (LocalConfiguration.current.screenHeightDp.dp - 360.dp).coerceAtLeast(320.dp)
                                        val viewerModifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 25.dp)
                                            .height(viewerHeight)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, Color.Gray, RoundedCornerShape(12.dp))

                                        if (document == null) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = viewerModifier.background(BaseTheme.FieldColor)
                                            ) {
                                                if (clickLoading) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(40.dp),
                                                        color = BaseTheme.BaseTextColor,
                                                        strokeWidth = 4.dp
                                                    )
                                                }
                                            }
                                        } else {
                                            ScrollTrackedPdfViewer(
                                                base64Data = document.templateInstance,
                                                modifier = viewerModifier,
                                                onPageInfo = { page, pages ->
                                                    pageInfo = page to pages
                                                    documentPageCounts[current.templateId] = pages
                                                },
                                                onReachedEnd = {
                                                    documentStatus[current.templateId] = DocumentReviewStatus.REVIEWED
                                                }
                                            )
                                        }

                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 25.dp)
                                        ) {
                                            if (pageInfo.second > 0) {
                                                Text(
                                                    text = String.format(s.signing.pageXOfY, pageInfo.first, pageInfo.second),
                                                    color = BaseTheme.BaseTextColor.copy(alpha = 0.7f),
                                                    fontFamily = InterFont,
                                                    fontSize = 13.sp
                                                )
                                                Spacer(Modifier.width(10.dp))
                                            }
                                            val reviewed =
                                                documentStatus[current.templateId] == DocumentReviewStatus.REVIEWED
                                            StatusChip(
                                                label = if (reviewed) s.signing.statusReviewed else s.signing.statusOpened,
                                                color = if (reviewed) BaseTheme.BaseGreenColor else accentColor()
                                            )
                                        }
                                    }

                                    // ---------- 3. CONSENT AND SIGN ----------
                                    SigningScreen.Consent -> {
                                        SimpleStepHeader(
                                            title = s.signing.consentAndSign,
                                            subtitle = if (isSingle) s.signing.coversDocument
                                            else String.format(s.signing.coversAllDocuments, total)
                                        )

                                        contextAwareSigningObject?.data?.confirmationMessage?.let { raw ->
                                            val confirmationMessage = remember(raw) {
                                                removeHtml(raw)
                                                    .replace(Regex("\\s*\\n\\s*"), " ")
                                                    .replace(Regex("\\s+"), " ")
                                                    .trim()
                                            }
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = confirmationMessage,
                                                color = BaseTheme.BaseTextColor,
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp,
                                                fontFamily = InterFont,
                                                fontWeight = FontWeight.Light,
                                                textAlign = TextAlign.Start,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 25.dp)
                                            )
                                        }

                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp)
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { if (!clickLoading) checked = it },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = accentColor(),
                                                    uncheckedColor = accentColor(),
                                                    checkmarkColor = BaseTheme.BaseTextColor,
                                                )
                                            )
                                            Column(Modifier.padding(top = 12.dp, end = 13.dp)) {
                                                Text(
                                                    text = s.iAgreeTerms,
                                                    color = BaseTheme.BaseTextColor,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp,
                                                    fontFamily = InterFont,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                selectedTemplates.forEachIndexed { index, t ->
                                                    Text(
                                                        text = nameOf(index, t),
                                                        color = BaseTheme.BaseTextColor.copy(alpha = 0.8f),
                                                        fontSize = 13.sp,
                                                        lineHeight = 20.sp,
                                                        fontFamily = InterFont,
                                                        modifier = Modifier.padding(top = 4.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(Modifier.height(20.dp))

                                        if (enableOtp && !isOtpValidated) {
                                            if (otpInputType == OtpChannelEnum.EMAIL.value) {
                                                SigningEmailWithOtp(
                                                    title = s.emailVerificationTitle,
                                                    contextAwareSigningModel = contextAwareSigningObject!!,
                                                    onValueChange = { otpValue = it },
                                                    onValid = {
                                                        isOtpValidated = true
                                                        verifyOtpRequestOtpModel = it
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 25.dp)
                                                )
                                            } else {
                                                SigningPhoneWithOtp(
                                                    title = s.phoneNumberLabel,
                                                    contextAwareSigningModel = contextAwareSigningObject!!,
                                                    onValueChange = { otpValue = it },
                                                    onValid = {
                                                        isOtpValidated = true
                                                        verifyOtpRequestOtpModel = it
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 25.dp)
                                                )
                                            }
                                        } else {
                                            if (enableDigitalSignature) {
                                                SignaturePad(
                                                    title = s.signatureTitle,
                                                    isLoading = clickLoading,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(170.dp)
                                                        .padding(horizontal = 25.dp),
                                                    onConfirmBase64 = { signature -> signatureB64 = signature }
                                                )
                                            } else if (clickLoading) {
                                                CenteredLoader()
                                            }
                                        }
                                    }

                                    // ---------- SIGNED DOCUMENT VIEWER ----------
                                    is SigningScreen.ViewSigned -> {
                                        val signed = documentWithTokensAndSinged
                                            .find { it?.templateId == current.templateId }
                                        if (signed != null) {
                                            DocumentPageFromUrl(
                                                url = signed.signatureResponseModel.signedDocumentUri,
                                                onCancel = { screen = SigningScreen.Documents }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ---------------- BOTTOM ACTIONS ----------------
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                // Extra bottom space so the last button is never hidden behind
                                // the navigation bar / gesture area when the user scrolls to the end.
                                .padding(top = 16.dp, bottom = 48.dp)
                        ) {
                            if (errorMessage != null && eventTypes == ContextAwareStepEventTypes.onTokensComplete) {
                                ErrorBanner(
                                    message = errorMessage,
                                    retryLabel = s.retry,
                                    onRetry = onDismissError
                                )
                                Spacer(Modifier.height(8.dp))
                            }

                            if (eventTypes == ContextAwareStepEventTypes.onTokensComplete ||
                                eventTypes == ContextAwareStepEventTypes.onSignature
                            ) {
                                when (screen) {
                                    SigningScreen.Documents -> if (allSigned) {
                                        SecondaryActionButton(
                                            text = if (isSingle) s.signing.download else s.signing.downloadAll,
                                            onClick = onDownloadAll
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        BaseClick(
                                            isNormalClick = contextAwareSigningObject!!.data.isNormalClick!!,
                                            label = s.next,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp, horizontal = 25.dp)
                                                .background(
                                                    brush = BaseTheme.BaseClickColor!!.toBrush(),
                                                    shape = RoundedCornerShape(28.dp)
                                                ),
                                            sliderModifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp, horizontal = 25.dp),
                                            onNext = { onNext() }
                                        )
                                    } else {
                                        if (!allReviewed) {
                                            Text(
                                                text = if (isSingle) s.signing.reviewDocumentToContinue
                                                else String.format(s.signing.reviewAllToContinue, total),
                                                color = BaseTheme.BaseTextColor.copy(alpha = 0.7f),
                                                fontFamily = InterFont,
                                                fontSize = 13.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        PrimaryActionButton(
                                            text = if (isSingle) s.signing.signDocument else s.signing.signAllDocuments,
                                            enabled = allReviewed,
                                            onClick = { screen = SigningScreen.Consent }
                                        )
                                    }

                                    is SigningScreen.Review -> PrimaryActionButton(
                                        text = s.signing.backToDocuments,
                                        enabled = true,
                                        onClick = { screen = SigningScreen.Documents }
                                    )

                                    SigningScreen.Consent -> if (!clickLoading) {
                                        PrimaryActionButton(
                                            text = if (enableOtp && !isOtpValidated) {
                                                s.validateOtpFirst
                                            } else {
                                                if (isSingle) s.signing.signDocument
                                                else String.format(s.signing.signNDocuments, total)
                                            },
                                            enabled = canSign,
                                            onClick = {
                                                val signature = if (enableDigitalSignature) signatureB64 ?: "" else ""
                                                onSignAll(signature, verifyOtpRequestOtpModel)
                                            }
                                        )
                                    }

                                    is SigningScreen.ViewSigned -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================ SMALL COMPOSABLES

@Composable
private fun CenteredLoader() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 50.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(40.dp),
            color = BaseTheme.BaseTextColor,
            strokeWidth = 4.dp
        )
    }
}

@Composable
private fun SimpleStepHeader(title: String, subtitle: String?) {
    Text(
        text = title,
        fontFamily = InterFont,
        fontWeight = FontWeight.Bold,
        color = BaseTheme.BaseTextColor,
        fontSize = 23.sp,
        lineHeight = 34.sp,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 25.dp)
    )
    if (!subtitle.isNullOrEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = BaseTheme.BaseTextColor.copy(alpha = 0.65f),
            fontSize = 14.sp,
            fontFamily = InterFont,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp)
        )
    }
}

/** Same header behaviour as before (SVG logo variant or text variant), with a fallback subtitle. */
@Composable
private fun DocumentsHeader(
    contextAwareSigningObject: ContextAwareSigningModel?,
    defaultTitle: String,
    fallbackSubtitle: String,
) {
    val data = contextAwareSigningObject?.data
    if (data != null &&
        !data.svgLogoUrl.isNullOrEmpty() &&
        !data.header.isNullOrEmpty() &&
        !data.subHeader.isNullOrEmpty()
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            LogoSvgUrl(
                url = data.svgLogoUrl,
                modifier = Modifier.size(width = 70.dp, height = 70.dp)
            )
            Text(
                text = data.header,
                fontFamily = InterFont,
                fontWeight = FontWeight.Bold,
                color = BaseTheme.BaseTextColor,
                fontSize = 23.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 20.dp, end = 20.dp)
            )
            Text(
                text = data.subHeader!!,
                fontFamily = InterFont,
                fontWeight = FontWeight.Medium,
                color = BaseTheme.BaseTextColor.copy(0.5F),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp, start = 20.dp, end = 20.dp)
            )
        }
    } else {
        SimpleStepHeader(
            title = data?.header ?: defaultTitle,
            subtitle = data?.subHeader ?: fallbackSubtitle
        )
    }
}

@Composable
private fun StatusChip(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = color,
            fontFamily = InterFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun SigningDocumentRow(
    title: String,
    chipLabel: String,
    chipColor: Color,
    trailing: String?,
    trailingColor: Color,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = BaseTheme.FieldColor),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = title,
                fontFamily = InterFont,
                fontWeight = FontWeight.SemiBold,
                color = BaseTheme.BaseTextColor,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(label = chipLabel, color = chipColor)
                Spacer(Modifier.weight(1f))
                if (trailing != null) {
                    Text(
                        text = trailing,
                        fontFamily = InterFont,
                        fontWeight = FontWeight.Medium,
                        color = trailingColor,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = { if (enabled) onClick() },
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 25.dp)
            .background(
                brush = if (enabled) BaseTheme.BaseClickColor!!.toBrush() else SolidColor(BaseTheme.FieldColor),
                shape = RoundedCornerShape(28.dp)
            )
    ) {
        Text(
            text = text,
            fontFamily = InterFont,
            fontWeight = BaseTheme.BaseClickFontWeight,
            color = BaseTheme.BaseSecondaryTextColor,
            modifier = Modifier.padding(vertical = 7.dp)
        )
    }
}

@Composable
private fun SecondaryActionButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 25.dp)
            .border(1.dp, accentColor(), RoundedCornerShape(999.dp))
    ) {
        Text(
            text = text,
            fontFamily = InterFont,
            color = accentColor(),
            fontWeight = BaseTheme.BaseClickFontWeight,
            modifier = Modifier.padding(vertical = 7.dp)
        )
    }
}

@Composable
private fun ErrorBanner(message: String, retryLabel: String, onRetry: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 25.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            fontFamily = InterFont,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = retryLabel,
            color = accentColor(),
            fontFamily = InterFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            modifier = Modifier
                .clickable { onRetry() }
                .padding(start = 12.dp)
        )
    }
}

// ============================================================================ SCROLL-TRACKED PDF VIEWER

/** Renders a base64 PDF page by page so we know the current page and when the user reached the end. */
private class PdfDocumentHolder private constructor(
    private val file: File,
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val pageAspectRatios: List<Float>,
) {
    private val lock = Any()
    private var closed = false

    val pageCount: Int get() = pageAspectRatios.size

    fun renderPage(index: Int, targetWidthPx: Int): Bitmap? = synchronized(lock) {
        if (closed || targetWidthPx <= 0) return null
        val page = renderer.openPage(index)
        try {
            val height = (targetWidthPx / pageAspectRatios[index]).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(targetWidthPx, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        } finally {
            page.close()
        }
    }

    fun close(): Unit = synchronized(lock) {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
        runCatching { file.delete() }
    }

    companion object {
        fun open(context: Context, base64Data: String): PdfDocumentHolder {
            val clean = base64Data.substringAfter("base64,", base64Data)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            val file = File.createTempFile("context_aware_", ".pdf", context.cacheDir)
            file.writeBytes(bytes)
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (e: Exception) {
                descriptor.close()
                file.delete()
                throw e
            }
            val ratios = (0 until renderer.pageCount).map { i ->
                val page = renderer.openPage(i)
                try {
                    page.width.toFloat() / page.height.coerceAtLeast(1)
                } finally {
                    page.close()
                }
            }
            return PdfDocumentHolder(file, descriptor, renderer, ratios)
        }
    }
}

private sealed interface PdfLoadState {
    object Loading : PdfLoadState
    data class Ready(val holder: PdfDocumentHolder) : PdfLoadState
    object Failed : PdfLoadState
}

@Composable
private fun ScrollTrackedPdfViewer(
    base64Data: String,
    modifier: Modifier,
    onPageInfo: (currentPage: Int, totalPages: Int) -> Unit,
    onReachedEnd: () -> Unit,
) {
    val context = LocalContext.current
    val currentOnPageInfo by rememberUpdatedState(onPageInfo)
    val currentOnReachedEnd by rememberUpdatedState(onReachedEnd)

    val state by produceState<PdfLoadState>(PdfLoadState.Loading, base64Data) {
        val holder = withContext(Dispatchers.IO) {
            runCatching { PdfDocumentHolder.open(context, base64Data) }.getOrNull()
        }
        value = if (holder != null && holder.pageCount > 0) PdfLoadState.Ready(holder) else PdfLoadState.Failed
        awaitDispose { holder?.close() }
    }

    when (val current = state) {
        PdfLoadState.Loading -> Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(BaseTheme.FieldColor)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                color = BaseTheme.BaseTextColor,
                strokeWidth = 4.dp
            )
        }

        PdfLoadState.Failed -> {
            // Can't track scrolling in the fallback viewer, so the document counts as reviewed once shown.
            LaunchedEffect(base64Data) { currentOnReachedEnd() }
            PdfViewerFromBase64(base64Data = base64Data, modifier = modifier)
        }

        is PdfLoadState.Ready -> BoxWithConstraints(modifier.background(Color(0xFFEDEDED))) {
            val holder = current.holder
            val total = holder.pageCount
            val renderWidthPx = with(LocalDensity.current) { maxWidth.roundToPx() }.coerceIn(1, 1600)
            val listState = rememberLazyListState()

            LaunchedEffect(listState, total) {
                snapshotFlow {
                    val hasLayout = listState.layoutInfo.visibleItemsInfo.isNotEmpty()
                    val atEnd = hasLayout && !listState.canScrollForward
                    val page = if (atEnd) total else (listState.firstVisibleItemIndex + 1).coerceAtMost(total)
                    page to atEnd
                }
                    .distinctUntilChanged()
                    .collect { (page, atEnd) ->
                        currentOnPageInfo(page, total)
                        if (atEnd) currentOnReachedEnd()
                    }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(count = total) { index ->
                    PdfPageImage(holder = holder, index = index, widthPx = renderWidthPx)
                }
            }
        }
    }
}

@Composable
private fun PdfPageImage(holder: PdfDocumentHolder, index: Int, widthPx: Int) {
    val bitmap by produceState<Bitmap?>(null, holder, index, widthPx) {
        value = withContext(Dispatchers.IO) { holder.renderPage(index, widthPx) }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(holder.pageAspectRatios[index])
            .background(Color.White)
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = Color.Gray,
                strokeWidth = 2.dp
            )
        }
    }
}

// ============================================================================ KEPT AS-IS (may be used elsewhere)

fun removeHtml(value: String): String {
    return Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
}

@Composable
fun DocumentRow(
    title: String,
    isApproved: Boolean,
    isActive: Boolean,
    onClick: () -> Unit
) {
    FlowEnvironmentalConditionsObject.getFlowEnvironmentalConditions()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) BaseTheme.FieldColor else BaseTheme.FieldColor.copy(alpha = 0.3f)
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive) {
                Icon(
                    imageVector = if (isApproved) Icons.Default.CheckCircleOutline else Icons.Default.FileOpen,
                    contentDescription = null,
                    tint = if (isApproved) BaseTheme.BaseGreenColor else accentColor(),
                    modifier = if (isApproved) Modifier.size(30.dp) else Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                fontFamily = InterFont,
                color = if (isActive) BaseTheme.BaseTextColor else BaseTheme.BaseTextColor.copy(alpha = 0.3f),
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.Visibility,
                contentDescription = null,
                tint = if (isActive) accentColor() else accentColor().copy(alpha = 0.3f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun DocumentPage(
    userDocumentResponseModel: CreateUserDocumentResponseModel?,
    isApproved: Boolean,
    isLoading: Boolean,
    onAccept: () -> Unit,
    onCancel: () -> Unit
) {
    FlowEnvironmentalConditionsObject.getFlowEnvironmentalConditions()

    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val pdfHeight = if (isApproved) {
        (screenHeight - 300.dp).coerceAtLeast(320.dp)
    } else {
        (screenHeight - 400.dp).coerceAtLeast(320.dp)
    }

    if (isLoading) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp)
                .height(pdfHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(BaseTheme.FieldColor)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                color = BaseTheme.BaseTextColor,
                strokeWidth = 4.dp
            )
        }
    } else if (userDocumentResponseModel != null) {
        PdfViewerFromBase64(
            base64Data = userDocumentResponseModel.templateInstance,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp)
                .height(pdfHeight)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, Color.Gray, RoundedCornerShape(12.dp))
        )

        if (!isApproved) {
            Spacer(Modifier.height(20.dp))
            PrimaryActionButton(text = flowStrings().approve, enabled = true, onClick = onAccept)
        }
    }

    Spacer(Modifier.height(15.dp))
    SecondaryActionButton(text = flowStrings().cancelButton, onClick = onCancel)
    Spacer(Modifier.height(20.dp))
}

@Composable
fun DocumentPageFromUrl(
    url: String,
    onCancel: () -> Unit
) {
    FlowEnvironmentalConditionsObject.getFlowEnvironmentalConditions()

    val pdfHeight = (LocalConfiguration.current.screenHeightDp.dp - 320.dp).coerceAtLeast(320.dp)

    PdfViewerFromUrl(
        url = url,
        fileName = "SignedDocument.pdf",
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(pdfHeight)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Color.Gray, RoundedCornerShape(12.dp))
    )

    Spacer(Modifier.height(15.dp))
    SecondaryActionButton(text = flowStrings().cancelButton, onClick = onCancel)
    Spacer(Modifier.height(20.dp))
}

// ============================================================================ FLOW HELPERS

private fun getValuesByKeys(keys: List<String>): String {
    val doneList = FlowController.getAllDoneSteps()
    val results = mutableMapOf<String, String>()

    doneList.forEach { step ->
        for (info in step.submitRequestModel!!.extractedInformation) {
            if (info.key in keys && !results.containsKey(info.key)) {
                results[info.key] = info.value
            }
        }
    }

    return keys.mapNotNull { results[it] }.joinToString(", ")
}

private fun getFaceImage(key: String): String {
    val doneList = FlowController.getAllDoneSteps()
    var result = ""
    doneList.forEach { step ->
        for (info in step.submitRequestModel!!.extractedInformation) {
            if (info.key == key) {
                result = info.value
            }
        }
    }
    return result
}