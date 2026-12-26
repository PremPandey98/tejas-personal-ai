package com.prem.tejas.ui.screens.assistant

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.domain.conversation.ConversationGenerationController
import com.prem.tejas.domain.conversation.CreateConversationUseCase
import com.prem.tejas.domain.conversation.GenerationState
import com.prem.tejas.domain.conversation.RenameConversationUseCase
import com.prem.tejas.domain.conversation.SendMessageOutcome
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.knowledge.KnowledgeCitationNavigation
import com.prem.tejas.domain.knowledge.KnowledgeCitationTarget
import com.prem.tejas.domain.memory.ExplicitMemoryIntent
import com.prem.tejas.domain.memory.ExplicitMemoryIntentDetector
import com.prem.tejas.domain.memory.MemoryConfirmationCoordinator
import com.prem.tejas.domain.memory.MemoryConfirmationMode
import com.prem.tejas.domain.memory.MemoryConfirmationResult
import com.prem.tejas.domain.memory.MemoryConfirmationState
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.repository.ConversationRepository
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.NoteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Production ViewModel for the TEJAS Assistant screen.
 *
 * Connects Room-backed [ConversationRepository] observations, the singleton
 * [ConversationGenerationController], [ActiveModelProvider], and [AppPreferencesProvider].
 * Holds zero direct references to DAOs, Room entities, or native JNI code.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AssistantViewModel internal constructor(
    private val appPreferencesProvider: AppPreferencesProvider,
    private val conversationRepository: ConversationRepository,
    private val createConversationUseCase: CreateConversationUseCase,
    private val renameConversationUseCase: RenameConversationUseCase,
    private val generationController: ConversationGenerationController,
    private val activeModelProvider: ActiveModelProvider,
    private val savedStateHandle: SavedStateHandle,
    private val explicitMemoryIntentDetector: ExplicitMemoryIntentDetector,
    private val memoryConfirmationCoordinator: MemoryConfirmationCoordinator,
    private val noteRepository: NoteRepository?,
    private val documentRepository: DocumentRepository?,
    @Suppress("UNUSED_PARAMETER") internalMarker: Unit
) : ViewModel() {

    @Inject
    constructor(
        appPreferencesProvider: AppPreferencesProvider,
        conversationRepository: ConversationRepository,
        createConversationUseCase: CreateConversationUseCase,
        renameConversationUseCase: RenameConversationUseCase,
        generationController: ConversationGenerationController,
        activeModelProvider: ActiveModelProvider,
        savedStateHandle: SavedStateHandle,
        explicitMemoryIntentDetector: ExplicitMemoryIntentDetector,
        memoryConfirmationCoordinator: MemoryConfirmationCoordinator,
        noteRepository: NoteRepository,
        documentRepository: DocumentRepository
    ) : this(
        appPreferencesProvider = appPreferencesProvider,
        conversationRepository = conversationRepository,
        createConversationUseCase = createConversationUseCase,
        renameConversationUseCase = renameConversationUseCase,
        generationController = generationController,
        activeModelProvider = activeModelProvider,
        savedStateHandle = savedStateHandle,
        explicitMemoryIntentDetector = explicitMemoryIntentDetector,
        memoryConfirmationCoordinator = memoryConfirmationCoordinator,
        noteRepository = noteRepository,
        documentRepository = documentRepository,
        internalMarker = Unit
    )

    constructor(
        appPreferencesProvider: AppPreferencesProvider,
        conversationRepository: ConversationRepository,
        createConversationUseCase: CreateConversationUseCase,
        renameConversationUseCase: RenameConversationUseCase,
        generationController: ConversationGenerationController,
        activeModelProvider: ActiveModelProvider,
        savedStateHandle: SavedStateHandle,
        explicitMemoryIntentDetector: ExplicitMemoryIntentDetector,
        memoryConfirmationCoordinator: MemoryConfirmationCoordinator
    ) : this(
        appPreferencesProvider = appPreferencesProvider,
        conversationRepository = conversationRepository,
        createConversationUseCase = createConversationUseCase,
        renameConversationUseCase = renameConversationUseCase,
        generationController = generationController,
        activeModelProvider = activeModelProvider,
        savedStateHandle = savedStateHandle,
        explicitMemoryIntentDetector = explicitMemoryIntentDetector,
        memoryConfirmationCoordinator = memoryConfirmationCoordinator,
        noteRepository = null,
        documentRepository = null,
        internalMarker = Unit
    )

    private val selectedConversationId = MutableStateFlow(
        savedStateHandle.get<Long>(KEY_CONVERSATION_ID)?.takeIf { it > 0L }
    )
    private val inputText = MutableStateFlow("")
    private val historySearchQuery = MutableStateFlow("")
    private val uiError = MutableStateFlow<String?>(null)
    private val dismissedFailedRequestId = MutableStateFlow<String?>(null)
    private val isInitializing = MutableStateFlow(true)
    private val sendInFlight = AtomicBoolean(false)
    private val creatingConversation = AtomicBoolean(false)
    private val selectionMutex = Mutex()
    private val pinInFlight = AtomicBoolean(false)
    private val deleteInFlight = AtomicBoolean(false)

    private val _events = MutableSharedFlow<AssistantUiEvent>()
    val events: SharedFlow<AssistantUiEvent> = _events.asSharedFlow()

    private val resolvedConfigFlow: StateFlow<ResolvedAssistantConfig> =
        appPreferencesProvider.observeResolvedConfig()
            .catch { emit(AssistantPreferencesResolver.resolve(null)) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = AssistantPreferencesResolver.resolve(null)
            )

    private val summariesFlow: StateFlow<List<ConversationSummary>> =
        conversationRepository.observeConversationSummaries()
            .catch {
                uiError.value = "Could not load conversation history."
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val activeConversationFlow: StateFlow<Conversation?> =
        selectedConversationId
            .flatMapLatest { id ->
                if (id == null) {
                    flowOf(null)
                } else {
                    conversationRepository.observeConversation(id)
                        .catch {
                            uiError.value = "Could not load the selected conversation."
                            emit(null)
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    private val activeMessagesFlow: StateFlow<List<ChatMessage>> =
        selectedConversationId
            .flatMapLatest { id ->
                if (id == null) {
                    flowOf(emptyList())
                } else {
                    conversationRepository.observeMessages(id)
                        .catch {
                            uiError.value = "Could not load messages."
                            emit(emptyList())
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val modelAvailabilityFlow: StateFlow<AssistantModelAvailability> =
        activeModelProvider.activeModelSnapshot
            .map(AssistantModelAvailability::fromSnapshot)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = AssistantModelAvailability.fromSnapshot(
                    activeModelProvider.activeModelSnapshot.value
                )
            )

    private data class ConversationSlice(
        val id: Long?,
        val conversation: Conversation?,
        val summaries: List<ConversationSummary>,
        val messages: List<ChatMessage>,
        val initializing: Boolean
    )

    private val conversationSliceFlow = combine(
        selectedConversationId,
        activeConversationFlow,
        summariesFlow,
        activeMessagesFlow,
        isInitializing
    ) { id, conv, summaries, messages, init ->
        ConversationSlice(
            id = id,
            conversation = conv,
            summaries = summaries,
            messages = messages,
            initializing = init
        )
    }

    private data class ControlSlice(
        val draft: String,
        val searchQuery: String,
        val genState: GenerationState,
        val memoryConfirmation: MemoryConfirmationState,
        val availability: AssistantModelAvailability,
        val config: ResolvedAssistantConfig,
        val error: String?
    )

    private val controlSliceFlow = combine(
        inputText,
        historySearchQuery,
        generationController.generationState,
        modelAvailabilityFlow,
        resolvedConfigFlow
    ) { draft, query, genState, availability, config ->
        ControlSlice(
            draft = draft,
            searchQuery = query,
            genState = genState,
            memoryConfirmation = MemoryConfirmationState.Idle,
            availability = availability,
            config = config,
            error = null
        )
    }.combine(memoryConfirmationCoordinator.state) { slice, memState ->
        slice.copy(memoryConfirmation = memState)
    }.combine(uiError) { slice, error ->
        slice.copy(error = error)
    }

    val uiState: StateFlow<AssistantUiState> = combine(
        conversationSliceFlow,
        controlSliceFlow,
        dismissedFailedRequestId,
        generationController.citationsByMessageId
    ) { slice, ctrl, dismissedId, citationsMap ->
        val mergedMessages = mergeMessagesWithStreamingOverlay(
            conversationId = slice.id,
            persisted = slice.messages,
            generationState = ctrl.genState,
            citationsByMessageId = citationsMap
        )
        val failedFromGen = (ctrl.genState as? GenerationState.Failed)
            ?.takeIf {
                it.conversationId == slice.id &&
                    it.requestId != dismissedId
            }
            ?.error
            ?.message
        val effectiveError = ctrl.error ?: failedFromGen

        val screenStatus = when {
            slice.initializing -> AssistantScreenStatus.INITIAL_LOADING
            effectiveError != null && mergedMessages.isEmpty() -> AssistantScreenStatus.ERROR
            mergedMessages.isEmpty() -> AssistantScreenStatus.EMPTY
            else -> AssistantScreenStatus.READY
        }

        AssistantUiState(
            status = screenStatus,
            conversationId = slice.id,
            conversationTitle = slice.conversation?.title ?: CreateConversationUseCase.DEFAULT_CONVERSATION_TITLE,
            conversations = slice.summaries,
            historySearchQuery = ctrl.searchQuery,
            messages = mergedMessages,
            inputText = ctrl.draft,
            generationState = ctrl.genState,
            memoryConfirmationState = ctrl.memoryConfirmation,
            modelAvailability = ctrl.availability,
            resolvedConfig = ctrl.config,
            uiError = effectiveError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = AssistantUiState(
            modelAvailability = modelAvailabilityFlow.value,
            resolvedConfig = resolvedConfigFlow.value
        )
    )

    init {
        initializeConversationState()
        observeDeletedSelectedConversation()
    }

    private fun initializeConversationState() {
        viewModelScope.launch {
            try {
                // Recover stale STREAMING rows before selecting/displaying any conversation.
                runCatching { generationController.recoverInterruptedMessages() }
                // Expire any stale memory confirmation from prior screen sessions.
                runCatching { memoryConfirmationCoordinator.checkTimeout() }

                selectionMutex.withLock {
                    // If a Home-entry token was already handled before init finished, keep it.
                    if (selectedConversationId.value != null &&
                        (savedStateHandle.get<Long>(KEY_LAST_HOME_ENTRY_TOKEN) ?: 0L) > 0L
                    ) {
                        val existing = conversationRepository.getConversation(selectedConversationId.value!!)
                        if (existing != null) {
                            return@withLock
                        }
                    }

                    val requestedId = selectedConversationId.value
                    val existingRequested = requestedId?.let { id ->
                        conversationRepository.getConversation(id)
                    }

                    val resolvedId = when {
                        existingRequested != null -> existingRequested.id
                        else -> {
                            val existingSummaries = conversationRepository.observeConversationSummaries().first()
                            if (existingSummaries.isNotEmpty()) {
                                existingSummaries.first().id
                            } else {
                                createFreshConversationInternal()
                            }
                        }
                    }
                    setSelectedConversation(resolvedId)
                }
            } catch (_: Throwable) {
                uiError.value = "Could not initialize conversation storage. Please try again."
            } finally {
                isInitializing.value = false
            }
        }
    }

    /**
     * Starts a fresh empty conversation once per intentional Home-to-Assistant entry token.
     *
     * Repeated calls with the same (or older) [token] — such as recompositions, configuration
     * changes, back navigation, or process recreation — are safely ignored because the last
     * consumed token is persisted in [SavedStateHandle].
     */
    fun onHomeEntry(token: Long) {
        if (token <= 0L) return
        val lastHandled = savedStateHandle.get<Long>(KEY_LAST_HOME_ENTRY_TOKEN) ?: 0L
        if (token <= lastHandled) return
        savedStateHandle[KEY_LAST_HOME_ENTRY_TOKEN] = token

        viewModelScope.launch {
            try {
                selectionMutex.withLock {
                    val newId = createFreshConversationInternal()
                    uiError.value = null
                    dismissedFailedRequestId.value = null
                    setSelectedConversation(newId)
                }
            } catch (_: Throwable) {
                uiError.value = "Could not create a new conversation."
            } finally {
                isInitializing.value = false
            }
        }
    }

    private fun observeDeletedSelectedConversation() {
        viewModelScope.launch {
            summariesFlow.collect { summaries ->
                if (isInitializing.value) return@collect
                val currentId = selectedConversationId.value ?: return@collect
                if (summaries.isNotEmpty() && summaries.none { it.id == currentId }) {
                    // Selected conversation was deleted — fall back to the most recent remaining one.
                    setSelectedConversation(summaries.first().id)
                }
            }
        }
    }

    fun updateInputText(text: String) {
        inputText.value = text
    }

    fun searchConversations(query: String) {
        historySearchQuery.value = query
    }

    fun clearHistorySearch() {
        historySearchQuery.value = ""
    }

    fun clearUiError() {
        uiError.value = null
        val failed = generationController.generationState.value as? GenerationState.Failed
        if (failed != null) {
            dismissedFailedRequestId.value = failed.requestId
        }
    }

    fun selectConversation(conversationId: Long) {
        if (conversationId <= 0L || conversationId == selectedConversationId.value) return
        uiError.value = null
        setSelectedConversation(conversationId)
    }

    fun startNewConversation() {
        if (!creatingConversation.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val currentId = selectedConversationId.value
                if (currentId != null && activeMessagesFlow.value.isEmpty() && !uiState.value.isGenerating) {
                    _events.emit(AssistantUiEvent.ShowNotice("Already in a new conversation"))
                    return@launch
                }
                val newId = createFreshConversationInternal()
                uiError.value = null
                setSelectedConversation(newId)
                _events.emit(AssistantUiEvent.ShowNotice("Started a new conversation"))
            } catch (_: Throwable) {
                uiError.value = "Could not create a new conversation."
            } finally {
                creatingConversation.set(false)
            }
        }
    }

    fun renameCurrentConversation(title: String) {
        val id = selectedConversationId.value ?: return
        renameConversation(id, title)
    }

    fun renameConversation(conversationId: Long, newTitle: String) {
        if (conversationId <= 0L) return
        viewModelScope.launch {
            try {
                renameConversationUseCase(conversationId, newTitle)
            } catch (iae: IllegalArgumentException) {
                val msg = iae.message ?: "Invalid conversation title."
                uiError.value = msg
                _events.emit(AssistantUiEvent.ShowNotice(msg))
            } catch (_: Throwable) {
                val msg = "Could not rename conversation."
                uiError.value = msg
                _events.emit(AssistantUiEvent.ShowNotice(msg))
            }
        }
    }

    fun toggleConversationPin(conversationId: Long) {
        if (conversationId <= 0L) return
        if (!pinInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val existing = conversationRepository.getConversation(conversationId) ?: return@launch
                conversationRepository.setPinned(
                    id = conversationId,
                    isPinned = !existing.isPinned
                )
            } catch (_: Throwable) {
                val msg = "Could not update pin status."
                uiError.value = msg
                _events.emit(AssistantUiEvent.ShowNotice(msg))
            } finally {
                pinInFlight.set(false)
            }
        }
    }

    fun deleteConversation(conversationId: Long) {
        if (conversationId <= 0L) return
        if (!deleteInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                // Active-generation safety: never delete a conversation while its generation is active.
                val activeGen = generationController.generationState.value
                val activeGenConvId = when (activeGen) {
                    is GenerationState.Preparing -> activeGen.conversationId
                    is GenerationState.Generating -> activeGen.conversationId
                    is GenerationState.Cancelling -> activeGen.conversationId
                    else -> null
                }
                if (activeGenConvId == conversationId) {
                    val msg = "Stop generation before deleting this conversation."
                    uiError.value = msg
                    _events.emit(AssistantUiEvent.ShowNotice(msg))
                    return@launch
                }

                val wasSelected = selectedConversationId.value == conversationId
                val pending = (memoryConfirmationCoordinator.state.value as? MemoryConfirmationState.AwaitingConfirmation)?.pending
                if (pending?.conversationId == conversationId) {
                    memoryConfirmationCoordinator.cancelPending(reasonCode = "CONVERSATION_DELETED")
                }
                val deletedRows = conversationRepository.deleteConversation(conversationId)
                if (deletedRows <= 0) {
                    return@launch
                }

                if (wasSelected) {
                    val remaining = conversationRepository.observeConversationSummaries().first()
                    val fallbackId = remaining.firstOrNull()?.id ?: createFreshConversationInternal()
                    setSelectedConversation(fallbackId)
                }
                uiError.value = null
            } catch (_: Throwable) {
                val msg = "Could not delete conversation."
                uiError.value = msg
                _events.emit(AssistantUiEvent.ShowNotice(msg))
            } finally {
                deleteInFlight.set(false)
            }
        }
    }

    fun sendMessage(prompt: String = inputText.value) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        if (!sendInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val activeGenState = generationController.generationState.value
                if (activeGenState is GenerationState.Preparing ||
                    activeGenState is GenerationState.Generating ||
                    activeGenState is GenerationState.Cancelling
                ) {
                    _events.emit(AssistantUiEvent.ShowNotice("Wait for the current response to finish or stop it first."))
                    return@launch
                }

                val convId = selectedConversationId.value ?: createFreshConversationInternal().also {
                    setSelectedConversation(it)
                }

                // 1. Check active memory confirmation FIRST so confirmation replies never route to
                // the LLM, passive extraction, or a second explicit remember command.
                // Unrelated normal chat messages safely cancel the pending confirmation and
                // continue through normal routing so they are never lost.
                val pendingState = memoryConfirmationCoordinator.state.value
                if (pendingState is MemoryConfirmationState.AwaitingConfirmation) {
                    val replyResult = memoryConfirmationCoordinator.handleReply(
                        conversationId = convId,
                        replyText = trimmed,
                        isAssistantMessage = false,
                        confirmationId = pendingState.pending.confirmationId
                    )
                    if (replyResult !is MemoryConfirmationResult.InvalidSession) {
                        persistUserMessage(convId, trimmed)
                        handleConfirmationReplyResult(
                            conversationId = convId,
                            result = replyResult,
                            clearInput = prompt == inputText.value
                        )
                        uiError.value = null
                        return@launch
                    }
                    // Unrelated message or stale session: pending confirmation is now cancelled;
                    // continue processing this message through normal intent/chat routing below.
                }

                // 2. Detect explicit remember command deterministically before invoking the LLM.
                val intent = explicitMemoryIntentDetector.detect(trimmed)
                if (intent is ExplicitMemoryIntent.RememberCommand) {
                    val userMessageId = persistUserMessage(convId, trimmed)
                    val statement = intent.statement ?: resolveImplicitRememberStatement(activeMessagesFlow.value)
                    if (statement.isNullOrBlank()) {
                        persistAssistantNoticeMessage(
                            conversationId = convId,
                            content = "Tell me what you'd like me to remember, and I'll confirm before saving it."
                        )
                    } else {
                        val reqResult = memoryConfirmationCoordinator.requestConfirmation(
                            conversationId = convId,
                            sourceMessageId = userMessageId.takeIf { it > 0L },
                            mode = MemoryConfirmationMode.TEXT,
                            statement = statement
                        )
                        val responseText = when (reqResult) {
                            is MemoryConfirmationResult.Awaiting -> reqResult.pending.promptText
                            is MemoryConfirmationResult.BlockedSensitive -> reqResult.safeMessage
                            is MemoryConfirmationResult.ReviewRequired -> reqResult.safeMessage
                            is MemoryConfirmationResult.Disabled -> reqResult.safeMessage
                            is MemoryConfirmationResult.AlreadyPending -> reqResult.safeMessage
                            else -> "I couldn't prepare that memory request. Please try phrasing it differently."
                        }
                        persistAssistantNoticeMessage(convId, responseText)
                    }
                    if (prompt == inputText.value) {
                        inputText.value = ""
                    }
                    uiError.value = null
                    return@launch
                }

                // 3. Normal chat flow (requires a ready local model).
                when (val avail = modelAvailabilityFlow.value) {
                    is AssistantModelAvailability.Ready -> Unit
                    is AssistantModelAvailability.Loading -> {
                        val msg = "Local AI model is still loading. Please wait."
                        uiError.value = msg
                        _events.emit(AssistantUiEvent.ShowNotice(msg))
                        return@launch
                    }
                    is AssistantModelAvailability.NotLoaded -> {
                        val msg = "Load ${avail.displayName} in AI Models before chatting."
                        uiError.value = msg
                        _events.emit(AssistantUiEvent.ShowNotice(msg))
                        return@launch
                    }
                    AssistantModelAvailability.NoModelSelected -> {
                        val msg = "Select and load a local AI model to start chatting."
                        uiError.value = msg
                        _events.emit(AssistantUiEvent.ShowNotice(msg))
                        return@launch
                    }
                    is AssistantModelAvailability.Unavailable -> {
                        uiError.value = avail.message
                        _events.emit(AssistantUiEvent.ShowNotice(avail.message))
                        return@launch
                    }
                }

                uiError.value = null
                when (val outcome = generationController.sendMessage(convId, trimmed)) {
                    is SendMessageOutcome.Accepted -> {
                        if (prompt == inputText.value) {
                            inputText.value = ""
                        }
                    }
                    is SendMessageOutcome.Rejected -> {
                        // Preserve user input on rejection/failure so nothing is lost.
                        uiError.value = outcome.error.message
                        _events.emit(AssistantUiEvent.ShowNotice(outcome.error.message))
                    }
                }
            } catch (_: Throwable) {
                uiError.value = "Could not send message. Please try again."
            } finally {
                sendInFlight.set(false)
            }
        }
    }

    /** Backwards-compatible alias for existing AssistantScreen wiring. */
    fun sendPrompt(prompt: String = inputText.value) {
        sendMessage(prompt)
    }

    fun cancelGeneration() {
        viewModelScope.launch {
            generationController.cancelActiveGeneration()
        }
    }

    /**
     * Explicit safe handling until Step 8/9 adds in-place turn replacement in the repository:
     * does not silently duplicate the original user message.
     */
    fun retryLastMessage() {
        viewModelScope.launch {
            if (!uiState.value.canRetryLastTurn) {
                _events.emit(AssistantUiEvent.ShowNotice("Nothing to retry right now."))
                return@launch
            }
            _events.emit(
                AssistantUiEvent.ShowNotice("In-place retry is not available yet — send the prompt again to regenerate.")
            )
        }
    }

    fun onCitationClick(citation: KnowledgeCitation) {
        viewModelScope.launch {
            val target = KnowledgeCitationNavigation.parseTarget(citation)
            if (target == null) {
                _events.emit(AssistantUiEvent.ShowNotice("This source link is unavailable."))
                return@launch
            }
            try {
                when (target) {
                    is KnowledgeCitationTarget.Note -> {
                        val repo = noteRepository
                        if (repo == null) {
                            _events.emit(AssistantUiEvent.ShowNotice("This note is currently unavailable."))
                            return@launch
                        }
                        val note = repo.getNoteById(target.noteId)
                        if (note == null || note.isTrashed) {
                            _events.emit(AssistantUiEvent.ShowNotice("This note is no longer available."))
                        } else {
                            _events.emit(AssistantUiEvent.OpenCitationTarget(target))
                        }
                    }
                    is KnowledgeCitationTarget.PdfPage -> {
                        val repo = documentRepository
                        if (repo == null) {
                            _events.emit(AssistantUiEvent.ShowNotice("This document is currently unavailable."))
                            return@launch
                        }
                        val doc = repo.getDocumentById(target.documentId)
                        if (doc == null || doc.isFileMissing) {
                            _events.emit(AssistantUiEvent.ShowNotice("This document is no longer available."))
                        } else {
                            _events.emit(AssistantUiEvent.OpenCitationTarget(target))
                        }
                    }
                    is KnowledgeCitationTarget.Document -> {
                        val repo = documentRepository
                        if (repo == null) {
                            _events.emit(AssistantUiEvent.ShowNotice("This document is currently unavailable."))
                            return@launch
                        }
                        val doc = repo.getDocumentById(target.documentId)
                        if (doc == null || doc.isFileMissing) {
                            _events.emit(AssistantUiEvent.ShowNotice("This document is no longer available."))
                        } else {
                            _events.emit(AssistantUiEvent.OpenCitationTarget(target))
                        }
                    }
                }
            } catch (_: Throwable) {
                _events.emit(AssistantUiEvent.ShowNotice("Could not open this source right now."))
            }
        }
    }

    fun onVoiceInputRequested() {
        val voice = resolvedConfigFlow.value.voicePolicy
        viewModelScope.launch {
            if (!voice.isVoiceInputAllowed) {
                _events.emit(
                    AssistantUiEvent.ShowNotice("Voice input is disabled in Text Only mode")
                )
            } else {
                _events.emit(
                    AssistantUiEvent.ShowNotice(
                        "Voice engine not connected yet (${voice.mode.label})"
                    )
                )
            }
        }
    }

    private suspend fun createFreshConversationInternal(): Long {
        val avail = modelAvailabilityFlow.value
        val modelId = (avail as? AssistantModelAvailability.Ready)?.modelId
            ?: (avail as? AssistantModelAvailability.NotLoaded)?.modelId
        val modelName = avail.let {
            when (it) {
                is AssistantModelAvailability.Ready -> it.displayName
                is AssistantModelAvailability.NotLoaded -> it.displayName
                is AssistantModelAvailability.Loading -> it.displayName
                else -> null
            }
        }
        return createConversationUseCase(
            title = CreateConversationUseCase.DEFAULT_CONVERSATION_TITLE,
            modelId = modelId,
            modelDisplayName = modelName
        )
    }

    fun confirmPendingMemory() {
        val convId = selectedConversationId.value ?: return
        val pending = (memoryConfirmationCoordinator.state.value as? MemoryConfirmationState.AwaitingConfirmation)?.pending ?: return
        if (pending.conversationId != convId) return
        viewModelScope.launch {
            val result = memoryConfirmationCoordinator.handleReply(
                conversationId = convId,
                replyText = "Yes",
                isAssistantMessage = false,
                confirmationId = pending.confirmationId
            )
            handleConfirmationReplyResult(
                conversationId = convId,
                result = result,
                clearInput = false
            )
        }
    }

    fun cancelPendingMemory() {
        val convId = selectedConversationId.value ?: return
        val pending = (memoryConfirmationCoordinator.state.value as? MemoryConfirmationState.AwaitingConfirmation)?.pending ?: return
        if (pending.conversationId != convId) return
        viewModelScope.launch {
            val result = memoryConfirmationCoordinator.cancelPending(reasonCode = "USER_CANCELLED")
            handleConfirmationReplyResult(
                conversationId = convId,
                result = result,
                clearInput = false
            )
        }
    }

    private suspend fun handleConfirmationReplyResult(
        conversationId: Long,
        result: MemoryConfirmationResult,
        clearInput: Boolean
    ) {
        val responseText = when (result) {
            is MemoryConfirmationResult.Awaiting -> result.pending.promptText
            is MemoryConfirmationResult.ConfirmedSaved -> "I'll remember that."
            is MemoryConfirmationResult.Rejected,
            is MemoryConfirmationResult.Cancelled -> "Okay, I won't save that."
            is MemoryConfirmationResult.Unclear -> result.promptText
            is MemoryConfirmationResult.TimedOut -> "That memory confirmation timed out, so I didn't save it."
            is MemoryConfirmationResult.BlockedSensitive -> result.safeMessage
            is MemoryConfirmationResult.ReviewRequired -> result.safeMessage
            is MemoryConfirmationResult.Disabled -> result.safeMessage
            is MemoryConfirmationResult.Duplicate -> "I already remember that."
            is MemoryConfirmationResult.AlreadyPending -> result.safeMessage
            MemoryConfirmationResult.NoPendingConfirmation,
            MemoryConfirmationResult.InvalidConfirmation,
            MemoryConfirmationResult.InvalidSession -> null
        }
        if (responseText != null) {
            persistAssistantNoticeMessage(conversationId, responseText)
        }
        if (clearInput) {
            inputText.value = ""
        }
    }

    private suspend fun persistUserMessage(conversationId: Long, content: String): Long {
        val now = System.currentTimeMillis()
        val id = conversationRepository.insertMessage(
            ChatMessage(
                id = 0L,
                conversationId = conversationId,
                role = ChatMessageRole.USER,
                content = content,
                status = ChatMessageStatus.COMPLETED,
                modelId = null,
                errorCode = null,
                errorMessage = null,
                promptTokens = null,
                generatedTokens = null,
                durationMs = null,
                createdAtMillis = now
            )
        )
        runCatching { conversationRepository.touchUpdatedAt(conversationId, now) }
        return id
    }

    private suspend fun persistAssistantNoticeMessage(conversationId: Long, content: String): Long {
        val now = System.currentTimeMillis()
        val id = conversationRepository.insertMessage(
            ChatMessage(
                id = 0L,
                conversationId = conversationId,
                role = ChatMessageRole.ASSISTANT,
                content = content,
                status = ChatMessageStatus.COMPLETED,
                modelId = null,
                errorCode = null,
                errorMessage = null,
                promptTokens = null,
                generatedTokens = null,
                durationMs = null,
                createdAtMillis = now
            )
        )
        runCatching { conversationRepository.touchUpdatedAt(conversationId, now) }
        return id
    }

    private fun resolveImplicitRememberStatement(messages: List<ChatMessage>): String? =
        messages.lastOrNull { it.role == ChatMessageRole.USER && it.content.isNotBlank() }?.content?.trim()

    private fun setSelectedConversation(id: Long) {
        val previous = selectedConversationId.value
        selectedConversationId.value = id
        savedStateHandle[KEY_CONVERSATION_ID] = id
        if (previous != null && previous != id) {
            viewModelScope.launch {
                memoryConfirmationCoordinator.onConversationSwitched(id)
            }
        }
    }

    private fun mergeMessagesWithStreamingOverlay(
        conversationId: Long?,
        persisted: List<ChatMessage>,
        generationState: GenerationState,
        citationsByMessageId: Map<Long, List<KnowledgeCitation>>
    ): List<AssistantUiMessage> {
        val overlayId = when (generationState) {
            is GenerationState.Generating ->
                if (generationState.conversationId == conversationId) generationState.assistantMessageId else null
            is GenerationState.Cancelling ->
                if (generationState.conversationId == conversationId) generationState.assistantMessageId else null
            else -> null
        }
        val overlayText = when (generationState) {
            is GenerationState.Generating ->
                if (generationState.conversationId == conversationId) generationState.content else null
            is GenerationState.Cancelling ->
                if (generationState.conversationId == conversationId) generationState.partialContent else null
            else -> null
        }

        return persisted.map { msg ->
            val useOverlay = overlayId != null && msg.id == overlayId && overlayText != null
            val messageCitations = if (msg.role == ChatMessageRole.ASSISTANT) {
                citationsByMessageId[msg.id].orEmpty()
            } else {
                emptyList()
            }
            AssistantUiMessage(
                id = msg.id,
                role = msg.role,
                content = if (useOverlay) overlayText else msg.content,
                status = msg.status,
                modelId = msg.modelId,
                errorMessage = msg.errorMessage,
                promptTokens = msg.promptTokens,
                generatedTokens = msg.generatedTokens,
                durationMs = msg.durationMs,
                createdAtMillis = msg.createdAtMillis,
                isStreamingOverlay = useOverlay,
                citations = messageCitations
            )
        }
    }

    companion object {
        const val KEY_CONVERSATION_ID = "conversation_id"
        const val KEY_LAST_HOME_ENTRY_TOKEN = "last_home_entry_token"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
