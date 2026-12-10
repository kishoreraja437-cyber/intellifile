package com.simats.intellifile.data.model



import com.google.gson.annotations.SerializedName



// --- User & Auth ---



data class UserDto(

    @SerializedName("id") val id: Int,

    @SerializedName("full_name") val full_name: String,

    @SerializedName("email") val email: String,

    @SerializedName("profile_image") val profile_image: String? = null,

    @SerializedName("profile_image_path") val profile_image_path: String? = null,

    @SerializedName("created_at") val created_at: String? = null

)



data class AuthResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("message") val message: String? = null,

    @SerializedName("token") val token: String? = null,

    @SerializedName("user") val user: UserDto? = null,

    @SerializedName("profile") val profile: UserDto? = null

)



data class LoginRequest(

    @SerializedName("email") val email: String,

    @SerializedName("password") val password: String

)



data class SignUpRequest(

    @SerializedName("full_name") val full_name: String,

    @SerializedName("email") val email: String,

    @SerializedName("password") val password: String

)



data class ForgotPasswordRequest(

    @SerializedName("email") val email: String,

    @SerializedName("new_password") val new_password: String,

    @SerializedName("confirm_password") val confirm_password: String? = null

)



data class ChangePasswordRequest(

    @SerializedName("current_password") val current_password: String,

    @SerializedName("new_password") val new_password: String

)



data class EditProfileRequest(

    @SerializedName("full_name") val full_name: String,

    @SerializedName("email") val email: String,

    @SerializedName("user_id") val user_id: Int? = null

)



data class UserSettingsDto(

    @SerializedName("theme_mode") val theme_mode: String = "SYSTEM",

    @SerializedName("important_alerts") val important_alerts: Boolean = true,

    @SerializedName("deadline_reminders") val deadline_reminders: Boolean = true,

    @SerializedName("new_doc_alerts") val new_doc_alerts: Boolean = true,

    @SerializedName("quiet_hours") val quiet_hours: Boolean = false

)



data class SettingsResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("message") val message: String? = null,

    @SerializedName("settings") val settings: UserSettingsDto? = null

)



data class UpdateSettingsRequest(

    @SerializedName("theme_mode") val theme_mode: String? = null,

    @SerializedName("important_alerts") val important_alerts: Int? = null,

    @SerializedName("deadline_reminders") val deadline_reminders: Int? = null,

    @SerializedName("new_doc_alerts") val new_doc_alerts: Int? = null,

    @SerializedName("quiet_hours") val quiet_hours: Int? = null,

    @SerializedName("user_id") val user_id: Int? = null,

    @SerializedName("email") val email: String? = null

)



// --- Documents ---



data class DocumentDto(

    @SerializedName("id") val id: Int,

    @SerializedName("user_id") val user_id: Int,

    @SerializedName("title") val title: String,

    @SerializedName("format") val format: String = "PDF",

    @SerializedName("file_size") val file_size: String = "1.0 MB",

    @SerializedName("file_path") val file_path: String? = null,

    @SerializedName("file_url") val file_url: String? = null,

    @SerializedName("category") val category: String = "General",

    @SerializedName("location") val location: String = "Internal Storage",

    @SerializedName("priority") val priority: String? = null,

    @SerializedName("is_bookmarked") val is_bookmarked: Boolean = false,

    @SerializedName("is_saved") val is_saved: Boolean = false,

    @SerializedName("total_pages") val total_pages: Int = 1,

    @SerializedName("content_text") val content_text: String? = null,

    @SerializedName("content_text_length") val content_text_length: Int = 0,

    @SerializedName("has_text") val has_text: Boolean = false,

    @SerializedName("insight_status") val insight_status: String = "PENDING",

    @SerializedName("document_overview") val document_overview: String? = null,

    @SerializedName("insight_overview") val insight_overview: String? = null,

    @SerializedName("insight_topics") val insight_topics: List<String> = emptyList(),

    @SerializedName("insight_key_points") val insight_key_points: List<String> = emptyList(),

    @SerializedName("insight_details") val insight_details: List<String> = emptyList(),

    @SerializedName("insight_insights") val insight_insights: List<String> = emptyList(),

    @SerializedName("insight_terms") val insight_terms: List<String> = emptyList(),

    @SerializedName("insight_conclusion") val insight_conclusion: String? = null,

    @SerializedName("insight_error") val insight_error: String? = null,

    @SerializedName("created_at") val created_at: String? = null,

    @SerializedName("last_accessed") val last_accessed: String? = null

)



data class DocumentListResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("documents") val documents: List<DocumentDto> = emptyList(),
    @SerializedName("results") val results: List<DocumentDto> = emptyList(),
    @SerializedName("message") val message: String? = null
) {
    val allDocuments: List<DocumentDto>
        get() = if (documents.isNotEmpty()) documents else results
}



data class DocumentDetailResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("document") val document: DocumentDto? = null,

    @SerializedName("message") val message: String? = null

)



data class DocumentUploadResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("message") val message: String? = null,

    @SerializedName("document") val document: DocumentDto? = null

)



data class PrioritySummaryItem(

    @SerializedName("title") val title: String? = null,

    @SerializedName("count") val count: Int = 0,

    @SerializedName("percentage") val percentage: Float = 0f,

    @SerializedName("count_text") val count_text: String? = null

)



data class PrioritySummary(

    @SerializedName("important") val important: PrioritySummaryItem? = null,

    @SerializedName("normal") val normal: PrioritySummaryItem? = null,

    @SerializedName("low") val low: PrioritySummaryItem? = null

)



data class StatisticsDto(

    @SerializedName("total_files") val total_files: Int = 0,

    @SerializedName("saved_files") val saved_files: Int = 0,

    @SerializedName("priority_summary") val priority_summary: PrioritySummary? = null,

    @SerializedName("formats") val formats: Map<String, Int> = emptyMap()

)



data class StatisticsResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("statistics") val statistics: StatisticsDto? = null,

    @SerializedName("message") val message: String? = null

)



data class SetPriorityRequest(

    @SerializedName("document_id") val document_id: Int,

    @SerializedName("priority") val priority: String

)



data class BookmarkRequest(

    @SerializedName("document_id") val document_id: Int,

    @SerializedName("is_bookmarked") val is_bookmarked: Int

)



data class DeleteDocumentRequest(

    @SerializedName("document_id") val document_id: Int

)



data class ShareDocumentRequest(

    @SerializedName("document_id") val document_id: Int,

    @SerializedName("recipient_email") val recipient_email: String,

    @SerializedName("permission") val permission: String = "View Only"

)



// --- AI & Chat ---



data class AiChatRequest(

    @SerializedName("message") val message: String,

    @SerializedName("conversation_id") val conversation_id: Int? = null,

    @SerializedName("category") val category: String? = null

)



data class RelatedFileDto(
    @SerializedName("id") val id: Int? = null,
    @SerializedName("title") val title: String,
    @SerializedName("format") val format: String? = null,
    @SerializedName("size") val size: String? = null,
    @SerializedName("dateText") val dateText: String? = null,
    @SerializedName("priority") val priority: String? = null,
    @SerializedName("page") val page: Int? = null,
    @SerializedName("paragraph_num") val paragraph_num: Int? = null,
    @SerializedName("line_start") val line_start: Int? = null,
    @SerializedName("line_end") val line_end: Int? = null,
    @SerializedName("section_heading") val section_heading: String? = null,
    @SerializedName("sheet_name") val sheet_name: String? = null,
    @SerializedName("snippet") val snippet: String? = null,
    @SerializedName("similarity") val similarity: Float? = null,
    @SerializedName("file_url") val file_url: String? = null,
    @SerializedName("file_path") val file_path: String? = null,
    @SerializedName("category") val category: String? = null,
    @SerializedName("source") val source: String? = null,
    @SerializedName("uri_string") val uri_string: String? = null
)



data class AiChatMessageDto(

    @SerializedName("id") val id: Int = 0,

    @SerializedName("sender") val sender: String,

    @SerializedName("text") val text: String,

    @SerializedName("time") val time: String? = null,

    @SerializedName("related_files") val related_files: List<RelatedFileDto>? = null,

    @SerializedName("files") val files: List<RelatedFileDto>? = null

)



data class AiChatResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("conversation_id") val conversation_id: Int = 0,
    @SerializedName("conversation_title") val conversation_title: String? = null,

    @SerializedName("category") val category: String? = null,

    @SerializedName("query_type") val query_type: String? = null,

    @SerializedName("message") val message: AiChatMessageDto? = null,

    @SerializedName("reply") val reply: String? = null,

    @SerializedName("related_files") val related_files: List<RelatedFileDto>? = null

)



data class AiConversationDto(

    @SerializedName("id") val id: Int,

    @SerializedName("title") val title: String,

    @SerializedName("snippet") val snippet: String = "",

    @SerializedName("category") val category: String = "GENERAL",

    @SerializedName("dateText") val dateText: String? = null,

    @SerializedName("timeText") val timeText: String? = null,

    @SerializedName("created_at") val created_at: String? = null

)



data class AiHistoryResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("count") val count: Int = 0,

    @SerializedName("history") val history: List<AiConversationDto> = emptyList(),

    @SerializedName("message") val message: String? = null

)



data class AiMessagesResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("conversation") val conversation: AiConversationDto? = null,

    @SerializedName("count") val count: Int = 0,

    @SerializedName("messages") val messages: List<AiChatMessageDto> = emptyList(),

    @SerializedName("message") val message: String? = null

)



data class AiSummarizeRequest(
    @SerializedName("document_id") val document_id: Int? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("content_text") val content_text: String? = null,
    @SerializedName("retry") val retry: Boolean = false
)

data class AiSummarizeResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("title") val title: String? = null,
    @SerializedName("format") val format: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("document_overview") val document_overview: String? = null,
    @SerializedName("overview") val overview: String? = null,
    @SerializedName("main_topics") val main_topics: List<String> = emptyList(),
    @SerializedName("key_points") val key_points: List<String> = emptyList(),
    @SerializedName("important_details") val important_details: List<String> = emptyList(),
    @SerializedName("important_insights") val important_insights: List<String> = emptyList(),
    @SerializedName("important_terms") val important_terms: List<String> = emptyList(),
    @SerializedName("conclusion") val conclusion: String? = null,
    @SerializedName("summary") val summary: String? = null,
    @SerializedName("bullet_points") val bullet_points: List<String> = emptyList(),
    @SerializedName("sentence_count") val sentence_count: Int = 0,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
) {
    val effectiveDocumentOverview: String
        get() = document_overview?.takeIf { it.isNotBlank() } ?: overview?.takeIf { it.isNotBlank() } ?: summary ?: ""

    val effectiveOverview: String
        get() = effectiveDocumentOverview

    val effectiveMainTopics: List<String>
        get() = main_topics

    val effectiveTopics: List<String>
        get() = main_topics

    val effectiveKeyPoints: List<String>
        get() = if (key_points.isNotEmpty()) key_points else bullet_points

    val effectiveImportantTerms: List<String>
        get() = important_terms

    val effectiveTerms: List<String>
        get() = important_terms

    val effectiveImportantInsights: List<String>
        get() = if (important_insights.isNotEmpty()) important_insights else important_details

    val effectiveDetails: List<String>
        get() = effectiveImportantInsights

    val effectiveConclusion: String
        get() = conclusion ?: ""
}



data class AiPredictRequest(

    @SerializedName("title") val title: String,

    @SerializedName("content_text") val content_text: String

)



data class AiPredictResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("category") val category: String = "General",

    @SerializedName("priority") val priority: String? = null,

    @SerializedName("confidence") val confidence: Float = 0f,

    @SerializedName("message") val message: String? = null

)



// --- Support & Feedback ---



data class FeedbackRequest(

    @SerializedName("rating") val rating: Int,

    @SerializedName("category") val category: String,

    @SerializedName("feedback_text") val feedback_text: String,

    @SerializedName("email") val email: String? = null

)



data class ContactRequest(

    @SerializedName("name") val name: String,

    @SerializedName("email") val email: String,

    @SerializedName("subject") val subject: String,

    @SerializedName("message") val message: String

)



data class GenericResponse(

    @SerializedName("success") val success: Boolean,

    @SerializedName("message") val message: String? = null,

    @SerializedName("share_url") val share_url: String? = null,

    @SerializedName("profile_image_url") val profile_image_url: String? = null,

    @SerializedName("profile_image") val profile_image: String? = null

)



data class UpdateFcmTokenRequest(
    @SerializedName("fcm_token") val fcm_token: String,
    @SerializedName("device_name") val device_name: String? = null,
    @SerializedName("user_id") val user_id: Int? = null,
    @SerializedName("email") val email: String? = null
)

data class PptConversionResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String? = null,
    @SerializedName("pdfUrl") val pdfUrl: String? = null,
    @SerializedName("pdfPath") val pdfPath: String? = null,
    @SerializedName("fileName") val fileName: String? = null,
    @SerializedName("totalPages") val totalPages: Int? = null,
    @SerializedName("cached") val cached: Boolean? = null,
    @SerializedName("error") val error: String? = null
)

