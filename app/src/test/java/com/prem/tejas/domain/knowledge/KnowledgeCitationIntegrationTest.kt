package com.prem.tejas.domain.knowledge

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.data.local.dao.KnowledgeSearchDao
import com.prem.tejas.data.local.dao.OcrSearchMatchRow
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.conversation.ConversationGenerationController
import com.prem.tejas.domain.conversation.CreateConversationUseCase
import com.prem.tejas.domain.conversation.GenerationRequestPreparer
import com.prem.tejas.domain.conversation.GenerationState
import com.prem.tejas.domain.conversation.PreparedRequestResult
import com.prem.tejas.domain.conversation.RenameConversationUseCase
import com.prem.tejas.domain.conversation.SendMessageOutcome
import com.prem.tejas.domain.conversation.SystemPromptBuilder
import com.prem.tejas.domain.memory.ExplicitMemoryIntentDetector
import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryConfirmationCoordinator
import com.prem.tejas.domain.memory.MemoryConfirmationMode
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.memory.MemoryRetrievalService
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ConversationTurnPair
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.repository.ConversationRepository
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.NoteRepository
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.ui.screens.assistant.AssistantUiEvent
import com.prem.tejas.ui.screens.assistant.AssistantViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeCitationIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- Label Formatting & Strict Target Validation ---

    @Test
    fun formatsCompactSafeCitationLabelsWithoutIdsOrPaths() {
        val note = KnowledgeCitation(KnowledgeSourceType.NOTE, "Project Plan", null, "note:42")
        val pdf = KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Resume", 3, "ocr:99:p3")
        val pdfNoPage = KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Notes Scan\n\tCopy", null, "ocr:7:p1")
        val doc = KnowledgeCitation(KnowledgeSourceType.DOCUMENT, "Interview Preparation", null, "doc:12")

        assertEquals("Note · Project Plan", KnowledgeCitationNavigation.formatLabel(note))
        assertEquals("PDF · Resume · Page 3", KnowledgeCitationNavigation.formatLabel(pdf))
        assertEquals("PDF · Notes Scan Copy", KnowledgeCitationNavigation.formatLabel(pdfNoPage))
        assertEquals("Document · Interview Preparation", KnowledgeCitationNavigation.formatLabel(doc))

        // No raw DB IDs or internal reference strings leak into labels.
        assertFalse(KnowledgeCitationNavigation.formatLabel(note).contains("42"))
        assertFalse(KnowledgeCitationNavigation.formatLabel(pdf).contains("99"))
        assertFalse(KnowledgeCitationNavigation.formatLabel(doc).contains("doc:"))
    }

    @Test
    fun parsesOnlyValidMatchingCitationTargetsAndRejectsUntrustedRefs() {
        assertEquals(
            KnowledgeCitationTarget.Note(12L),
            KnowledgeCitationNavigation.parseTarget(
                KnowledgeCitation(KnowledgeSourceType.NOTE, "Plan", null, "note:12")
            )
        )
        assertEquals(
            KnowledgeCitationTarget.PdfPage(5L, 3),
            KnowledgeCitationNavigation.parseTarget(
                KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Resume", 3, "ocr:5:p3")
            )
        )
        assertEquals(
            KnowledgeCitationTarget.Document(7L),
            KnowledgeCitationNavigation.parseTarget(
                KnowledgeCitation(KnowledgeSourceType.DOCUMENT, "Spec", null, "doc:7")
            )
        )

        // Rejected malformed, mismatched, zero/negative, or path-like refs.
        val invalid = listOf(
            KnowledgeCitation(KnowledgeSourceType.NOTE, "Bad", null, "note:0"),
            KnowledgeCitation(KnowledgeSourceType.NOTE, "Bad", null, "note:-5"),
            KnowledgeCitation(KnowledgeSourceType.NOTE, "Bad", null, "ocr:5:p1"),
            KnowledgeCitation(KnowledgeSourceType.NOTE, "Bad", null, "/data/user/0/com.prem.tejas/files/secret"),
            KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Bad", 2, "ocr:5:p3"),
            KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Bad", null, "ocr:5:p0"),
            KnowledgeCitation(KnowledgeSourceType.DOCUMENT, "Bad", null, "note:7"),
            KnowledgeCitation(KnowledgeSourceType.DOCUMENT, "Bad", null, "doc:7;DROP TABLE notes")
        )
        invalid.forEach { citation ->
            assertNull("Expected null for ${citation.stableRef}", KnowledgeCitationNavigation.parseTarget(citation))
        }
    }

    // --- Memory Confirmation Bypass in GenerationRequestPreparer ---

    @Test
    fun generationRequestPreparerSkipsKnowledgeRetrievalWhenMemoryConfirmationPending() = runTest(testDispatcher) {
        val dao = FakeKnowledgeSearchDao().apply {
            notes = listOf(
                NoteEntity(1L, "Kotlin Plan", "Use coroutines and Room.", NoteCategory.WORK, "kotlin", false, false, false, null, 1L, 2L)
            )
        }
        val config = AssistantPreferencesResolver.resolve(null)
        val prefs = object : AppPreferencesProvider {
            override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = MutableStateFlow(config)
            override suspend fun getResolvedConfig(): ResolvedAssistantConfig = config
        }
        val preparer = GenerationRequestPreparer(
            preferencesProvider = prefs,
            systemPromptBuilder = SystemPromptBuilder(),
            memoryRetrievalService = MemoryRetrievalService(FakePersonalMemoryRepository(), clockMillis = { 1000L }),
            knowledgeQueryIntentDetector = KnowledgeQueryIntentDetector(),
            knowledgeRetrievalService = KnowledgeRetrievalService(dao, KnowledgeQueryNormalizer(), KnowledgeChunkSelector(), testDispatcher)
        )

        val result = preparer.prepare(
            persistedHistory = emptyList(),
            latestUserPrompt = "Find my notes about Kotlin",
            contextWindowTokens = 2048,
            hasPendingMemoryConfirmation = true
        ) as PreparedRequestResult.Ready

        assertEquals(0, dao.noteCalls)
        assertEquals(0, dao.ocrCalls)
        assertTrue(result.citations.isEmpty())
        assertFalse(result.request.systemPrompt.orEmpty().contains("<retrieved_knowledge>"))
    }

    // --- AssistantViewModel Citation Association, Navigation, Missing Sources, Confirmation Bypass ---

    @Test
    fun viewModelAssociatesCitationsWithExactAssistantMessageAndDoesNotLeak() = runTest(testDispatcher) {
        val convRepo = FakeConversationRepository()
        val genController = FakeGenerationController()
        val noteCitation = KnowledgeCitation(KnowledgeSourceType.NOTE, "Project Plan", null, "note:1")
        val pdfCitation = KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Resume", 3, "ocr:2:p3")

        convRepo.seedConversation(1L, "Work")
        convRepo.insertMessage(message(id = 10L, conversationId = 1L, role = ChatMessageRole.USER, content = "Check plan"))
        convRepo.insertMessage(message(id = 11L, conversationId = 1L, role = ChatMessageRole.ASSISTANT, content = "Here is your plan."))
        convRepo.insertMessage(message(id = 12L, conversationId = 1L, role = ChatMessageRole.USER, content = "Thanks!"))
        convRepo.insertMessage(message(id = 13L, conversationId = 1L, role = ChatMessageRole.ASSISTANT, content = "You're welcome!"))

        genController.citations.value = mapOf(
            10L to listOf(noteCitation), // Must NEVER show on USER message
            11L to listOf(noteCitation, pdfCitation)
        )

        val vm = createViewModel(convRepo, genController, FakeNoteRepository(), FakeDocumentRepository())
        val collector = launch { vm.uiState.collect {} }
        runCurrent()

        val msgs = vm.uiState.value.messages
        assertEquals(4, msgs.size)
        assertTrue(msgs[0].citations.isEmpty())
        assertEquals(listOf(noteCitation, pdfCitation), msgs[1].citations)
        assertTrue(msgs[2].citations.isEmpty())
        assertTrue(msgs[3].citations.isEmpty())

        // Switch away and back — citations remain bound to exact message ID 11.
        convRepo.seedConversation(2L, "Other")
        vm.selectConversation(2L)
        runCurrent()
        assertTrue(vm.uiState.value.messages.isEmpty())

        vm.selectConversation(1L)
        runCurrent()
        assertEquals(listOf(noteCitation, pdfCitation), vm.uiState.value.messages.first { it.id == 11L }.citations)
        assertTrue(vm.uiState.value.messages.first { it.id == 13L }.citations.isEmpty())

        collector.cancel()
    }

    @Test
    fun viewModelValidatesCitationTargetsAndHandlesMissingOrInvalidSourcesSafely() = runTest(testDispatcher) {
        val convRepo = FakeConversationRepository().apply { seedConversation(1L, "Test") }
        val genController = FakeGenerationController()
        val noteRepo = FakeNoteRepository().apply {
            notes[1L] = Note(id = 1L, title = "Active Note", content = "Hello", createdAtMillis = 1L, updatedAtMillis = 2L)
            notes[2L] = Note(id = 2L, title = "Trashed Note", content = "Bye", isTrashed = true, createdAtMillis = 1L, updatedAtMillis = 2L)
        }
        val docRepo = FakeDocumentRepository().apply {
            docs[10L] = doc(id = 10L, title = "Resume.pdf", missing = false)
            docs[11L] = doc(id = 11L, title = "Deleted.pdf", missing = true)
        }

        val vm = createViewModel(convRepo, genController, noteRepo, docRepo)
        val events = mutableListOf<AssistantUiEvent>()
        val eventJob = launch { vm.events.collect { events.add(it) } }
        val stateJob = launch { vm.uiState.collect {} }
        runCurrent()

        // Valid targets navigate.
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.NOTE, "Active Note", null, "note:1"))
        runCurrent()
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Resume", 3, "ocr:10:p3"))
        runCurrent()
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.DOCUMENT, "Resume", null, "doc:10"))
        runCurrent()

        // Missing / trashed / malformed emit safe notices and do NOT navigate.
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.NOTE, "Trashed", null, "note:2"))
        runCurrent()
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.NOTE, "Gone", null, "note:999"))
        runCurrent()
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.OCR_PAGE, "Deleted", 1, "ocr:11:p1"))
        runCurrent()
        vm.onCitationClick(KnowledgeCitation(KnowledgeSourceType.NOTE, "Bad", null, "invalid-ref"))
        runCurrent()

        assertEquals(
            AssistantUiEvent.OpenCitationTarget(KnowledgeCitationTarget.Note(1L)),
            events[0]
        )
        assertEquals(
            AssistantUiEvent.OpenCitationTarget(KnowledgeCitationTarget.PdfPage(10L, 3)),
            events[1]
        )
        assertEquals(
            AssistantUiEvent.OpenCitationTarget(KnowledgeCitationTarget.Document(10L)),
            events[2]
        )
        assertTrue(events[3] is AssistantUiEvent.ShowNotice)
        assertTrue(events[4] is AssistantUiEvent.ShowNotice)
        assertTrue(events[5] is AssistantUiEvent.ShowNotice)
        assertTrue(events[6] is AssistantUiEvent.ShowNotice)
        assertEquals(7, events.size)

        eventJob.cancel()
        stateJob.cancel()
    }

    @Test
    fun pendingMemoryConfirmationReplyBypassesGenerationControllerCompletely() = runTest(testDispatcher) {
        val convRepo = FakeConversationRepository().apply { seedConversation(1L, "Memory") }
        val genController = FakeGenerationController()
        val memRepo = FakePersonalMemoryRepository()
        val memCoordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L },
            timeoutScope = backgroundScope
        )

        val vm = createViewModel(convRepo, genController, FakeNoteRepository(), FakeDocumentRepository(), memCoordinator)
        val stateJob = launch { vm.uiState.collect {} }
        runCurrent()

        memCoordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 100L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer concise answers"
        )
        runCurrent()

        vm.sendMessage("Yes")
        runCurrent()

        assertEquals(0, genController.sentCalls.size)
        stateJob.cancel()
    }

    // --- Fakes ---

    private fun createViewModel(
        convRepo: FakeConversationRepository,
        genController: FakeGenerationController,
        noteRepo: NoteRepository,
        docRepo: DocumentRepository,
        memCoordinator: MemoryConfirmationCoordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = FakePersonalMemoryRepository(),
            timeoutScope = kotlinx.coroutines.CoroutineScope(testDispatcher)
        )
    ): AssistantViewModel {
        val config = AssistantPreferencesResolver.resolve(null)
        val prefs = object : AppPreferencesProvider {
            override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = MutableStateFlow(config)
            override suspend fun getResolvedConfig(): ResolvedAssistantConfig = config
        }
        val activeModel = object : ActiveModelProvider {
            override val activeModelSnapshot: StateFlow<ActiveModelSnapshot> = MutableStateFlow(ActiveModelSnapshot())
        }
        return AssistantViewModel(
            appPreferencesProvider = prefs,
            conversationRepository = convRepo,
            createConversationUseCase = CreateConversationUseCase(convRepo),
            renameConversationUseCase = RenameConversationUseCase(convRepo),
            generationController = genController,
            activeModelProvider = activeModel,
            savedStateHandle = SavedStateHandle(),
            explicitMemoryIntentDetector = ExplicitMemoryIntentDetector(),
            memoryConfirmationCoordinator = memCoordinator,
            noteRepository = noteRepo,
            documentRepository = docRepo
        )
    }

    private fun message(id: Long, conversationId: Long, role: ChatMessageRole, content: String) = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = role,
        content = content,
        status = ChatMessageStatus.COMPLETED,
        modelId = null,
        errorCode = null,
        errorMessage = null,
        promptTokens = null,
        generatedTokens = null,
        durationMs = null,
        createdAtMillis = id * 100L
    )

    private fun doc(id: Long, title: String, missing: Boolean) = Document(
        id = id,
        title = title,
        originalFileName = title,
        mimeType = "application/pdf",
        fileExtension = "pdf",
        category = DocumentCategory.OTHER,
        fileSizeBytes = 1024L,
        sha256Hash = "abc",
        localFilePath = "/internal/$id",
        sourceDisplayName = title,
        importedAtMillis = 1L,
        updatedAtMillis = 2L,
        isFileMissing = missing
    )

    private class FakeGenerationController : ConversationGenerationController {
        override val generationState: StateFlow<GenerationState> = MutableStateFlow(GenerationState.Idle)
        val citations = MutableStateFlow<Map<Long, List<KnowledgeCitation>>>(emptyMap())
        override val citationsByMessageId: StateFlow<Map<Long, List<KnowledgeCitation>>> = citations.asStateFlow()
        val sentCalls = mutableListOf<Pair<Long, String>>()
        override suspend fun sendMessage(conversationId: Long, userText: String, reservedOutputTokens: Int): SendMessageOutcome {
            sentCalls.add(conversationId to userText)
            return SendMessageOutcome.Accepted("r1", conversationId, 1L, 2L)
        }
        override suspend fun cancelActiveGeneration() = Unit
        override suspend fun recoverInterruptedMessages(): Int = 0
    }

    private class FakeConversationRepository : ConversationRepository {
        private val conversations = MutableStateFlow<List<Conversation>>(emptyList())
        private val messagesByConv = MutableStateFlow<Map<Long, List<ChatMessage>>>(emptyMap())
        private var nextMsgId = 100L
        private var nextConvId = 10L

        fun seedConversation(id: Long, title: String) {
            conversations.value = conversations.value.filterNot { it.id == id } +
                Conversation(id, title, null, null, false, id, id)
        }

        override fun observeConversationSummaries(): Flow<List<ConversationSummary>> = conversations.map { list ->
            list.map { c ->
                val msgs = messagesByConv.value[c.id].orEmpty()
                ConversationSummary(c.id, c.title, msgs.lastOrNull()?.content, msgs.lastOrNull()?.role, msgs.size, c.modelDisplayName, c.isPinned, c.createdAtMillis, c.updatedAtMillis)
            }
        }
        override fun observeConversation(id: Long): Flow<Conversation?> = conversations.map { list -> list.firstOrNull { it.id == id } }
        override suspend fun getConversation(id: Long): Conversation? = conversations.value.firstOrNull { it.id == id }
        override suspend fun createConversation(title: String, modelId: String?, modelDisplayName: String?, createdAtMillis: Long): Long {
            val id = nextConvId++
            seedConversation(id, title)
            return id
        }
        override suspend fun renameConversation(id: Long, title: String, updatedAtMillis: Long) = Unit
        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun updateModelSnapshot(id: Long, modelId: String?, modelDisplayName: String?, updatedAtMillis: Long) = Unit
        override suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long) = Unit
        override suspend fun deleteConversation(id: Long): Int {
            conversations.value = conversations.value.filterNot { it.id == id }
            return 1
        }
        override fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> = messagesByConv.map { it[conversationId].orEmpty() }
        override suspend fun getMessages(conversationId: Long): List<ChatMessage> = messagesByConv.value[conversationId].orEmpty()
        override suspend fun insertMessage(message: ChatMessage): Long {
            val assigned = if (message.id > 0L) message.id else nextMsgId++
            val stored = message.copy(id = assigned)
            val current = messagesByConv.value.toMutableMap()
            current[message.conversationId] = current[message.conversationId].orEmpty() + stored
            messagesByConv.value = current
            return assigned
        }
        override suspend fun createTurnPair(conversationId: Long, userContent: String, modelId: String?, modelDisplayName: String?, nowMillis: Long): ConversationTurnPair {
            val u = ChatMessage(nextMsgId++, conversationId, ChatMessageRole.USER, userContent, ChatMessageStatus.COMPLETED, null, null, null, null, null, null, nowMillis)
            val a = ChatMessage(nextMsgId++, conversationId, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.STREAMING, modelId, null, null, null, null, null, nowMillis)
            insertMessage(u); insertMessage(a)
            return ConversationTurnPair(u, a)
        }
        override suspend fun updateStreamingContent(messageId: Long, content: String): Int = 1
        override suspend fun finalizeMessage(messageId: Long, conversationId: Long, content: String, status: ChatMessageStatus, errorCode: String?, errorMessage: String?, promptTokens: Int?, generatedTokens: Int?, durationMs: Long?, updatedAtMillis: Long): Int = 1
        override suspend fun recoverInterruptedMessages(errorCode: String, errorMessage: String): Int = 0
    }

    private class FakeNoteRepository : NoteRepository {
        val notes = mutableMapOf<Long, Note>()
        override fun observeActiveNotes(): Flow<List<Note>> = flowOf(notes.values.toList())
        override fun observePinnedNotes(): Flow<List<Note>> = flowOf(emptyList())
        override fun observeArchivedNotes(): Flow<List<Note>> = flowOf(emptyList())
        override fun observeTrashedNotes(): Flow<List<Note>> = flowOf(emptyList())
        override fun searchActiveNotes(query: String): Flow<List<Note>> = flowOf(emptyList())
        override suspend fun getNoteById(id: Long): Note? = notes[id]
        override suspend fun insertNote(note: Note): Long = note.id
        override suspend fun updateNote(note: Note) = Unit
        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun setArchived(id: Long, isArchived: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun moveToTrash(id: Long, trashedAtMillis: Long) = Unit
        override suspend fun restoreFromTrash(id: Long, updatedAtMillis: Long) = Unit
        override suspend fun deletePermanently(id: Long) = Unit
    }

    private class FakeDocumentRepository : DocumentRepository {
        val docs = mutableMapOf<Long, Document>()
        override fun observeDocuments(): Flow<List<Document>> = flowOf(docs.values.toList())
        override suspend fun getDocumentById(id: Long): Document? = docs[id]
        override suspend fun findBySha256(sha256Hash: String): Document? = null
        override suspend fun importDocuments(uris: List<Uri>, defaultCategory: DocumentCategory, onProgress: (DocumentImportProgress) -> Unit): List<DocumentImportOutcome> = emptyList()
        override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) = Unit
        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) = Unit
        override suspend fun deleteDocument(id: Long) = Unit
        override suspend fun verifyFileAvailability(): Int = 0
    }

    private class FakeKnowledgeSearchDao : KnowledgeSearchDao {
        var noteCalls = 0
        var ocrCalls = 0
        var notes: List<NoteEntity> = emptyList()
        override suspend fun searchActiveNotesFts(ftsQuery: String, limit: Int): List<NoteEntity> { noteCalls++; return notes }
        override suspend fun searchActiveNotesByTagOrCategory(likePattern: String, limit: Int): List<NoteEntity> = emptyList()
        override suspend fun searchDocumentsMetadata(likePattern: String, limit: Int): List<DocumentEntity> = emptyList()
        override suspend fun searchOcrPagesFts(ftsQuery: String, limit: Int): List<OcrSearchMatchRow> { ocrCalls++; return emptyList() }
        override fun observeActiveNoteCount(): Flow<Int> = MutableStateFlow(0)
        override fun observeDocumentCount(): Flow<Int> = MutableStateFlow(0)
        override fun observeOcrIndexedPageCount(): Flow<Int> = MutableStateFlow(0)
        override fun observeOcrCompletedDocumentCount(): Flow<Int> = MutableStateFlow(0)
    }

    private class FakePersonalMemoryRepository : PersonalMemoryRepository {
        private val dummyItem = ProfileMemoryItem(
            id = 1L,
            category = MemoryCategory.PREFERENCES,
            title = "Preference",
            content = "I prefer concise answers",
            approvalStatus = MemoryApprovalStatus.APPROVED,
            sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
            createdAtMillis = 1L,
            updatedAtMillis = 1L
        )
        override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> = MutableStateFlow(emptyList())
        override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> = emptyList()
        override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> = MutableStateFlow(emptyList())
        override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> = emptyList()
        override suspend fun saveManualMemory(category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun saveExplicitChatMemory(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun savePendingSuggestion(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun approvePendingMemory(memoryId: Long, nowMillis: Long, allowReplaceOnConflict: Boolean): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun rejectPendingMemory(memoryId: Long, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun updateMemory(memoryId: Long, category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun replaceMemory(oldMemoryId: Long, replacement: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummyItem)
        override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) = Unit
        override suspend fun deleteMemory(memoryId: Long) = Unit
        override suspend fun clearAllMemories() = Unit
        override suspend fun handleConversationDeleted(conversationId: Long) = Unit
    }
}

