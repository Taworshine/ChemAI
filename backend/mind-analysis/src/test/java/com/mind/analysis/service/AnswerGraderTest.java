package com.mind.analysis.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnswerGraderTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void acceptsChoiceWithExplanationInReferenceAnswer() {
        assertTrue(AnswerGrader.matchesNormal("B", "B。原电池中较活泼金属作负极", objectMapper));
        assertTrue(AnswerGrader.matchesNormal("答案：B", "B。原电池中较活泼金属作负极", objectMapper));
        assertTrue(AnswerGrader.matchesNormal("B。因为锌更活泼", "B", objectMapper));
        assertFalse(AnswerGrader.matchesNormal("C", "B。原电池中较活泼金属作负极", objectMapper));
    }

    @Test
    void normalizesChemicalSuperscriptsAndEquationFormatting() {
        assertTrue(AnswerGrader.matchesNormal("Fe³⁺、Cu²⁺", "Fe3+、Cu2+", objectMapper));
        assertFalse(AnswerGrader.matchesNormal("Fe²⁺、Cu²⁺", "Fe3+、Cu2+", objectMapper));
        assertTrue(AnswerGrader.matchesNormal(
                "Fe + 2HCl = FeCl₂ + H₂↑", "2HCl + Fe → FeCl2 + H2", objectMapper));
        assertFalse(AnswerGrader.matchesNormal(
                "Fe + HCl = FeCl₂ + H₂↑", "2HCl + Fe → FeCl2 + H2", objectMapper));
    }

    @Test
    void acceptsTextConclusionBeforeParentheticalFormula() {
        assertTrue(AnswerGrader.matchesNormal("氢气", "氢气（H2）", objectMapper));
        assertFalse(AnswerGrader.matchesNormal("氧气", "氢气（H2）", objectMapper));
    }

    @Test
    void keepsStructuredRequiredKeywordValidation() throws Exception {
        var answer = objectMapper.readTree("{\"required\":[\"氢气\",\"H2\"]}");
        assertTrue(AnswerGrader.matches("产生氢气，即 H2", answer));
        assertFalse(AnswerGrader.matches("产生氢气", answer));
    }
}
