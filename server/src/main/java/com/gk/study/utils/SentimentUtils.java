package com.gk.study.utils;

/**
 * 基于情感词词典的评论情感分析。
 * 优先识别“不好用/不满意/没效果”等否定表达，再统计正面词，避免“不好用”被误判为正面。
 */
public final class SentimentUtils {

    private static final String[] POSITIVE_WORDS = {
            "好用", "推荐", "满意", "舒服", "不错", "有效", "效果好",
            "划算", "便宜", "正品", "温和", "清爽", "喜欢", "赞", "棒"
    };

    private static final String[] NEGATIVE_PHRASES = {
            "不好用", "不太好用", "不好", "不推荐", "不满意", "不太满意",
            "不怎么样", "没效果", "没有效果", "没用", "不太行", "不行",
            "差劲", "垃圾", "难用", "骗子", "后悔", "假货", "过敏",
            "刺痛", "失望", "坑", "退款", "退货", "差评", "恶心",
            "廉价", "骗人", "劣质", "糟糕", "差"
    };

    private static final char[] NEGATION_CHARS = {'不', '没', '无', '别', '太'};

    private SentimentUtils() {
    }

    public static String analyze(String content) {
        if (content == null || content.trim().isEmpty()) {
            return "中性";
        }

        String text = content;
        int score = 0;

        for (String phrase : NEGATIVE_PHRASES) {
            int index = text.indexOf(phrase);
            while (index >= 0) {
                score--;
                index = text.indexOf(phrase, index + 1);
            }
        }
        for (String phrase : NEGATIVE_PHRASES) {
            text = text.replace(phrase, "，");
        }

        for (String word : POSITIVE_WORDS) {
            int index = text.indexOf(word);
            while (index >= 0) {
                if (!isNegated(text, index)) {
                    score++;
                }
                index = text.indexOf(word, index + 1);
            }
        }

        if (score > 0) {
            return "积极";
        }
        if (score < 0) {
            return "消极";
        }
        return "中性";
    }

    private static boolean isNegated(String text, int index) {
        for (int offset = 1; offset <= 2 && index - offset >= 0; offset++) {
            char c = text.charAt(index - offset);
            for (char negation : NEGATION_CHARS) {
                if (c == negation) {
                    return true;
                }
            }
        }
        return false;
    }
}
