package com.howdy.echowave.domain.model

/**
 * InnerTube search filter chips. Param strings verified against
 * Echo-Music `YouTube.SearchFilter` (GPL-3.0 donor, see CREDITS.md) —
 * passed verbatim as the `params` field of the search body.
 */
enum class SearchFilter(val params: String) {
    // These are JSON body values, so preserve their Base64 padding verbatim.
    // URL-escaping '=' here makes InnerTube ignore the filter.
    SONGS("EgWKAQIIAWoKEAkQBRAKEAMQBA=="),
    VIDEOS("EgWKAQIQAWoKEAkQChAFEAMQBA=="),
    ALBUMS("EgWKAQIYAWoKEAkQChAFEAMQBA=="),
    ARTISTS("EgWKAQIgAWoKEAkQChAFEAMQBA=="),
}
