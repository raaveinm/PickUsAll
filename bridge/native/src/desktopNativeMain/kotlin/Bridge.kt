@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

import com.raaveinm.core.profile.ProfileQuery
import com.raaveinm.core.profile.parseProfileQuery
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.toKString
import kotlin.native.CName

@CName("picasso_abi_version")
fun abiVersion(): Int = 1

/** Borrows a NUL-terminated UTF-8 query for this call. Zero means no numeric ID. */
@CName("picasso_profile_id")
fun profileId(query: CPointer<ByteVar>?): Long {
    if (query == null) return 0
    return (parseProfileQuery(query.toKString()) as? ProfileQuery.ById)?.steamId ?: 0
}
