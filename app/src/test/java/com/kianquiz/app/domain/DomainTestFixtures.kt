package com.kianquiz.app.domain

fun question(
    id: String = "q1",
    number: Int = 1,
    topic: String = "قلب",
    source: String = "پره‌انترنی",
    stem: String = "سوال نمونه",
    options: List<String> = listOf("الف", "ب", "ج", "د"),
    correct: Int = 0,
    explanation: String = "توضیح",
    correction: String = ""
): Question = Question(id, number, topic, source, stem, options, correct, explanation, correction)
