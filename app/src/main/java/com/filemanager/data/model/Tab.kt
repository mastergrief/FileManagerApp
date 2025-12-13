package com.filemanager.data.model

import java.util.UUID

data class Tab(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val title: String
)
