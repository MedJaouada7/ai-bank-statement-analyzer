package com.medj.ai_bank_statement_analyzer.enrichment.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the language model stage, bound from {@code app.categorization.llm}.
 *
 * @param enabled whether the stage runs at all
 * @param model chat model name, stored with every result
 * @param promptVersion name of the prompt file under {@code prompts/}, without extension
 * @param temperature sampling temperature, 0 for reproducible answers
 * @param seed random seed for the model
 * @param numCtx context window in tokens
 * @param numPredict maximum number of generated tokens
 * @param keepAlive how long Ollama keeps the model in memory
 * @param fewShotCount maximum number of retrieved examples shown to the model, 0 for none
 * @param fewShotMinSimilarity examples less similar than this are not shown
 * @param autoAcceptConfidence answers scoring at least this are not sent to review
 * @param autoAcceptMinExamples an answer is only auto-accepted if at least this many shown examples
 *     agree with it
 * @param maxConcurrent maximum number of simultaneous model calls
 */
@ConfigurationProperties(prefix = "app.categorization.llm")
public record LlmProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("llama3.2:3b-instruct-q4_K_M") String model,
        @DefaultValue("categorization-v2") String promptVersion,
        @DefaultValue("0.0") double temperature,
        @DefaultValue("42") int seed,
        @DefaultValue("2048") int numCtx,
        @DefaultValue("40") int numPredict,
        @DefaultValue("10m") String keepAlive,
        @DefaultValue("4") int fewShotCount,
        @DefaultValue("0.65") double fewShotMinSimilarity,
        @DefaultValue("0.75") double autoAcceptConfidence,
        @DefaultValue("2") int autoAcceptMinExamples,
        @DefaultValue("1") int maxConcurrent) {}
