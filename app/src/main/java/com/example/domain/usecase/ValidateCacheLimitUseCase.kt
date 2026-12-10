package com.example.domain.usecase

import javax.inject.Inject

enum class CacheUnit {
    MB,
    GB
}

sealed interface CacheLimitValidationResult {
    data class Valid(val bytes: Long) : CacheLimitValidationResult
    data class Invalid(val errorEn: String, val errorBn: String) : CacheLimitValidationResult
}

/**
 * Validates custom cache limit typed by the user between 50 MB and 50 GB.
 * Rejects empty, zero, negative, non-numeric, or out-of-range inputs with bilingual error messages.
 */
class ValidateCacheLimitUseCase @Inject constructor() {
    operator fun invoke(input: String, unit: CacheUnit): CacheLimitValidationResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return CacheLimitValidationResult.Invalid(
                errorEn = "Please enter a cache limit.",
                errorBn = "অনুগ্রহ করে ক্যাশ সীমা লিখুন।"
            )
        }
        val number = trimmed.toDoubleOrNull()
        if (number == null) {
            return CacheLimitValidationResult.Invalid(
                errorEn = "Please enter a valid numeric value.",
                errorBn = "অনুগ্রহ করে একটি সঠিক সংখ্যা লিখুন।"
            )
        }
        if (number <= 0.0) {
            return CacheLimitValidationResult.Invalid(
                errorEn = "Cache limit must be greater than zero.",
                errorBn = "ক্যাশ সীমা অবশ্যই শূন্যের চেয়ে বড় হতে হবে।"
            )
        }
        val bytes = when (unit) {
            CacheUnit.MB -> (number * 1024.0 * 1024.0).toLong()
            CacheUnit.GB -> (number * 1024.0 * 1024.0 * 1024.0).toLong()
        }
        val minBytes = 50L * 1024L * 1024L // 50 MB
        val maxBytes = 50L * 1024L * 1024L * 1024L // 50 GB

        if (bytes < minBytes) {
            return CacheLimitValidationResult.Invalid(
                errorEn = "Minimum cache limit is 50 MB.",
                errorBn = "সর্বনিম্ন অফলাইন ক্যাশ সীমা ৫০ মেগাবাইট।"
            )
        }
        if (bytes > maxBytes) {
            return CacheLimitValidationResult.Invalid(
                errorEn = "Maximum cache limit is 50 GB.",
                errorBn = "সর্বোচ্চ অফলাইন ক্যাশ সীমা ৫০ গিগাবাইট।"
            )
        }
        return CacheLimitValidationResult.Valid(bytes)
    }
}
