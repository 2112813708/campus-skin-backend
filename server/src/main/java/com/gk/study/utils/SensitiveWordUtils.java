package com.gk.study.utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * 敏感词过滤：命中词替换为同长度星号。
 */
public final class SensitiveWordUtils {

    private static volatile Set<String> sensitiveWords;

    private SensitiveWordUtils() {
    }

    public static String filter(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        for (String word : loadWords()) {
            result = result.replace(word, repeatStar(word.length()));
        }
        return result;
    }

    private static String repeatStar(int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append('*');
        }
        return sb.toString();
    }

    private static Set<String> loadWords() {
        if (sensitiveWords != null) {
            return sensitiveWords;
        }
        synchronized (SensitiveWordUtils.class) {
            if (sensitiveWords == null) {
                Set<String> words = new HashSet<>();
                try (InputStream is = SensitiveWordUtils.class.getClassLoader().getResourceAsStream("sensitive-words.txt")) {
                    if (is != null) {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                        String line;
                        while ((line = reader.readLine()) != null) {
                            String word = line.trim();
                            if (!word.isEmpty()) {
                                words.add(word);
                            }
                        }
                    }
                } catch (IOException e) {
                    // 加载失败时保持空词库，不阻塞评论功能
                }
                sensitiveWords = words;
            }
        }
        return sensitiveWords;
    }
}
