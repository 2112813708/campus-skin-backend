package com.gk.study.utils;

import com.gk.study.entity.SkinReport;

import java.util.ArrayList;
import java.util.List;

/**
 * 根据每个人的肤质评分生成个性化护肤建议和护肤流程。
 */
public final class SkinAdvisor {

    private SkinAdvisor() {
    }

    public static String advice(SkinReport report) {
        List<String> tips = new ArrayList<>();
        String skinType = report.getSkinType() == null ? "未知" : report.getSkinType();
        tips.add("本次检测为" + skinType + "肤质，综合评分" + value(report.getSkinScore()) + "分，"
                + scoreComment(report.getSkinScore()));

        if (value(report.getOilScore()) >= 55) {
            tips.add("你的出油指数为" + value(report.getOilScore()) + "，T区偏油，建议早晚使用温和氨基酸洁面，"
                    + "选择清爽型水乳，减少厚重面霜，外出时注意吸油和补涂防晒");
        } else if (value(report.getOilScore()) <= 35) {
            tips.add("你的出油指数为" + value(report.getOilScore()) + "，皮脂分泌偏少，"
                    + "洁面后要尽快补水并用乳液或面霜锁水，避免过度清洁");
        }

        if (value(report.getMoistureScore()) < 45) {
            tips.add("水分指数只有" + value(report.getMoistureScore()) + "，皮肤处于缺水状态，"
                    + "建议使用含玻尿酸、神经酰胺的保湿精华，每周2-3次补水面膜");
        } else if (value(report.getMoistureScore()) >= 70) {
            tips.add("水分指数为" + value(report.getMoistureScore()) + "，保湿状态较好，继续保持规律补水和防晒即可");
        }

        if (value(report.getSensitivityScore()) >= 50) {
            tips.add("敏感指数为" + value(report.getSensitivityScore()) + "，皮肤屏障偏脆弱，"
                    + "停用酒精和高浓度酸类产品，优先选择舒缓修护类成分，新产品先做耳后测试");
        }
        if (value(report.getAcneScore()) >= 45) {
            tips.add("痘痘指数为" + value(report.getAcneScore()) + "，检测到较明显痘痘或痘印迹象，"
                    + "避免手挤，洁面后使用清爽的祛痘修护产品，必要时到皮肤科就诊");
        }
        if (value(report.getRednessScore()) >= 45) {
            tips.add("泛红指数为" + value(report.getRednessScore()) + "，面颊容易泛红，"
                    + "建议使用含积雪草、泛醇的舒缓产品，并加强防晒");
        }
        if (value(report.getPoresScore()) >= 50) {
            tips.add("毛孔指数为" + value(report.getPoresScore()) + "，毛孔纹理较明显，"
                    + "每周进行1次温和清洁或泥膜，避免频繁使用撕拉面膜");
        }
        if (value(report.getDarkCircleScore()) >= 45) {
            tips.add("黑眼圈指数为" + value(report.getDarkCircleScore()) + "，眼下暗沉较明显，"
                    + "保证睡眠并使用含咖啡因或视黄醇衍生物的眼部护理产品");
        }
        tips.add("以上建议基于本次照片的光线和角度，仅供护肤参考，严重皮肤问题请及时就医");
        return String.join("；", tips);
    }

    public static List<String> routine(SkinReport report) {
        List<String> routine = new ArrayList<>();
        String skinType = report.getSkinType() == null ? "" : report.getSkinType();
        boolean sensitive = value(report.getSensitivityScore()) >= 50;
        boolean acne = value(report.getAcneScore()) >= 45;
        boolean dry = value(report.getMoistureScore()) < 45;

        routine.add("早间流程：温和洁面 → 爽肤水 → " + (sensitive ? "舒缓修护精华" : "保湿/控油精华")
                + " → " + (dry ? "滋润面霜" : "清爽乳液") + " → 防晒");
        routine.add("夜间流程：卸妆/洁面 → 爽肤水 → " + (acne ? "祛痘修护精华" : "修护精华")
                + " → 眼霜 → " + (dry ? "保湿面霜" : "清爽面霜"));
        if (sensitive) {
            routine.add("每周护理：以舒缓修护为主，暂停去角质和刷酸，面膜每周1-2次");
        } else if (acne) {
            routine.add("每周护理：温和清洁1-2次，使用祛痘面膜或局部修护产品，避免过度摩擦");
        } else {
            routine.add("每周护理：温和去角质1次，补水面膜2-3次，保持规律作息");
        }
        if (skinType.contains("油")) {
            routine.add("重点提醒：T区可以局部使用控油产品，U区注意保湿，避免全脸使用强清洁产品");
        } else if (skinType.contains("干")) {
            routine.add("重点提醒：减少热水洗脸，洁面后3分钟内完成保湿，室内可使用加湿器");
        } else if (skinType.contains("敏感")) {
            routine.add("重点提醒：精简护肤步骤，新产品单独特试，避免频繁更换护肤品");
        }
        return routine;
    }

    private static int value(Integer score) {
        return score == null ? 0 : score;
    }

    private static String scoreComment(Integer score) {
        int value = value(score);
        if (value >= 85) {
            return "整体状态很好，继续保持当前护肤习惯";
        }
        if (value >= 70) {
            return "整体状态良好，针对偏弱项目加强护理即可";
        }
        if (value >= 55) {
            return "存在一些需要改善的皮肤问题，建议按下面的建议调整";
        }
        return "皮肤问题相对明显，建议优先修护屏障并咨询专业人士";
    }
}
