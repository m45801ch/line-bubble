package com.example.data

enum class AppSource(
    val displayName: String,
    val primaryPackageName: String,
    val supportedPackageNames: List<String>,
) {
    LINE(
        displayName = "LINE",
        primaryPackageName = "jp.naver.line.android",
        supportedPackageNames = listOf("jp.naver.line.android"),
    ),
    LINE_WORKS(
        displayName = "LINE WORKS",
        primaryPackageName = "com.worksmobile.works",
        supportedPackageNames = listOf("com.worksmobile.works", "com.naver.works"),
    );

    companion object {
        fun fromPackageName(packageName: String): AppSource? =
            entries.firstOrNull { packageName in it.supportedPackageNames }
    }
}
