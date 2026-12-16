package com.lagradost.cloudstream3.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Host-compatibility stub for CloudStream's Cloudflare solver.
 * Acts as a transparent, pass-through HTTP interceptor.
 */
class CloudflareKiller : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}