package com.eventpulse.app.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface EventPulseApiService {

    @POST("events/extract")
    suspend fun extractEvent(
        @Body request: ExtractRequest
    ): Response<ExtractResponse>

    @GET("events/discover")
    suspend fun getDiscoverEvents(
        @Query("tags") tags: String? = null,
        @Query("category") category: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20
    ): Response<DiscoverResponse>

    @POST("feedback")
    suspend fun sendFeedback(
        @Body request: FeedbackRequest
    ): Response<FeedbackResponse>
}
