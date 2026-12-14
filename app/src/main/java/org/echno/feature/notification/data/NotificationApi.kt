package org.echno.feature.notification.data

import org.echno.core.network.dto.MessageResponseDto
import org.echno.core.network.dto.PageDto
import org.echno.feature.notification.data.dto.MarkAllReadDto
import org.echno.feature.notification.data.dto.NotificationDto
import org.echno.feature.notification.data.dto.UnreadCountDto
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The signed-in user's inbox in the selected organization. Every endpoint answers about the caller, so
 * none takes an employee id. Each one answers 403 when the user has no employee record in the
 * organization: there is no inbox to serve. Runs after an organization is chosen:
 * `OrganizationInterceptor` adds `X-Organization-Id`.
 */
interface NotificationApi {
    /** A page of the user's notifications, newest first. [pageNo] is zero-based. */
    @GET("api/v1/notifications")
    suspend fun getNotifications(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<NotificationDto>

    /** A page of the ones not yet read, newest first. */
    @GET("api/v1/notifications/unread")
    suspend fun getUnreadNotifications(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<NotificationDto>

    @GET("api/v1/notifications/unread-count")
    suspend fun getUnreadCount(): UnreadCountDto

    /** 403 when it is addressed to someone else, 404 when there is no such notification here. */
    @PATCH("api/v1/notifications/{id}/read")
    suspend fun markAsRead(@Path("id") id: Long): MessageResponseDto

    @POST("api/v1/notifications/mark-all-read")
    suspend fun markAllAsRead(): MarkAllReadDto
}
