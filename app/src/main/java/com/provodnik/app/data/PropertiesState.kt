package com.provodnik.app.data

data class PropertiesState(
    val title: String,
    val rows: List<Pair<String, String>>? = null,
    val loading: Boolean = true,
)
