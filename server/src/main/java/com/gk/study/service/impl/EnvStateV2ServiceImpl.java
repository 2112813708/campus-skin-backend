package com.gk.study.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.entity.EnvironmentData;
import com.gk.study.service.EnvStateV2Service;
import com.gk.study.service.EnvironmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EnvStateV2ServiceImpl implements EnvStateV2Service {

    private static final Logger log = LoggerFactory.getLogger(EnvStateV2ServiceImpl.class);
    private static final double RIDGE_LAMBDA = 0.15;
    private static final double TEMP_SCALE = 50.0;
    private static final double HUMIDITY_SCALE = 100.0;
    private static final double LIGHT_SCALE = 1000.0;
    private static final String DEFAULT_DEVICE_ID = "stm32-01";
    private static final String MODEL_VERSION = "env-state-v2";

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${world.model.v2.path:model/env-state-v2.json}")
    private String modelPath;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile ModelData model;

    @PostConstruct
    public void loadModel() {
        File file = new File(modelPath);
        if (!file.exists()) {
            return;
        }
        try {
            model = objectMapper.readValue(file, ModelData.class);
            log.info("Loaded env-state-v2 model from {}", file.getAbsolutePath());
        } catch (Exception e) {
            log.warn("Unable to load env-state-v2 model: {}", e.getMessage());
        }
    }

    @Scheduled(initialDelay = 20000L, fixedDelay = 3600000L)
    public void scheduledTraining() {
        try {
            if (model == null) {
                train();
            }
        } catch (Exception e) {
            log.info("env-state-v2 automatic training skipped: {}", e.getMessage());
        }
    }

    @Override
    public synchronized Map<String, Object> train() {
        String deviceId = resolveDeviceId();
        List<Sample> samples = buildSamples(deviceId);
        if (samples.size() < 4) {
            throw new IllegalArgumentException("环境数据不足，至少需要 5 条连续记录，当前可训练样本 "
                    + samples.size() + " 条");
        }

        int testCount = samples.size() >= 10 ? Math.max(1, (int) Math.round(samples.size() * 0.2))
                : 1;
        int trainCount = samples.size() - testCount;
        List<Sample> trainSamples = samples.subList(0, trainCount);
        List<Sample> testSamples = samples.subList(trainCount, samples.size());

        double[][] trainMatrix = new double[trainSamples.size()][8];
        double[] tempTargets = new double[trainSamples.size()];
        double[] humidityTargets = new double[trainSamples.size()];
        double[] lightTargets = new double[trainSamples.size()];
        for (int index = 0; index < trainSamples.size(); index++) {
            Sample sample = trainSamples.get(index);
            trainMatrix[index] = features(sample);
            tempTargets[index] = sample.nextTemperature / TEMP_SCALE;
            humidityTargets[index] = sample.nextHumidity / HUMIDITY_SCALE;
            lightTargets[index] = sample.nextLight / LIGHT_SCALE;
        }

        double[] tempCoefficients = ridge(trainMatrix, tempTargets);
        double[] humidityCoefficients = ridge(trainMatrix, humidityTargets);
        double[] lightCoefficients = ridge(trainMatrix, lightTargets);

        ModelData trained = new ModelData();
        trained.version = MODEL_VERSION;
        trained.deviceId = deviceId;
        trained.trainedAt = now();
        trained.sampleCount = samples.size();
        trained.trainCount = trainSamples.size();
        trained.testCount = testSamples.size();
        trained.featureNames = Arrays.asList(
                "intercept", "temperature", "humidity", "light", "occupancy",
                "humidifier", "fan", "lamp");
        trained.temperatureCoefficients = tempCoefficients;
        trained.humidityCoefficients = humidityCoefficients;
        trained.lightCoefficients = lightCoefficients;
        evaluate(trained, testSamples);
        persist(trained);
        model = trained;
        return status();
    }

    @Override
    public Map<String, Object> status() {
        ModelData current = model;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("model", MODEL_VERSION);
        result.put("trained", current != null);
        if (current == null) {
            result.put("message", "模型尚未训练");
            return result;
        }
        result.put("deviceId", current.deviceId);
        result.put("trainedAt", current.trainedAt);
        result.put("sampleCount", current.sampleCount);
        result.put("trainCount", current.trainCount);
        result.put("testCount", current.testCount);
        result.put("dataSufficient", current.sampleCount >= 100);
        result.put("qualityLevel", current.sampleCount >= 100 ? "usable" : "demo-small-sample");
        if (current.sampleCount < 100) {
            result.put("qualityWarning", "当前样本较少，模型可用于流程演示，不能作为稳定生产能力");
        }
        result.put("temperature", metrics(current.temperatureMae, current.temperatureRmse,
                current.baselineTemperatureMae));
        result.put("humidity", metrics(current.humidityMae, current.humidityRmse,
                current.baselineHumidityMae));
        result.put("light", metrics(current.lightMae, current.lightRmse,
                current.baselineLightMae));
        result.put("featureNames", current.featureNames);
        result.put("checkpoint", new File(modelPath).getAbsolutePath());
        return result;
    }

    @Override
    public Map<String, Object> predict(String deviceId, String actionType, Boolean occupancy) {
        String safeDeviceId = StringUtils.hasText(deviceId) ? deviceId : resolveDeviceId();
        EnvironmentData latest = latestEnvironment(safeDeviceId);
        if (latest == null) {
            throw new IllegalArgumentException("没有可用于预测的环境数据");
        }
        return predictFromValues(safeDeviceId,
                number(latest.getTemperature(), 25),
                number(latest.getHumidity(), 50),
                number(latest.getLight(), 300),
                occupancy == null || occupancy,
                actionType);
    }

    @Override
    public Map<String, Object> plan(String deviceId, Boolean occupancy) {
        ModelData current = requireModel();
        String safeDeviceId = !StringUtils.hasText(deviceId) ? current.deviceId : deviceId;
        EnvironmentData latest = latestEnvironment(safeDeviceId);
        if (latest == null) {
            throw new IllegalArgumentException("没有可用于规划的环境数据");
        }
        double temperature = number(latest.getTemperature(), 25);
        double humidity = number(latest.getHumidity(), 50);
        double light = number(latest.getLight(), 300);
        boolean occupied = occupancy == null || occupancy;
        List<Map<String, Object>> candidates = new ArrayList<>();
        addCandidate(candidates, current, safeDeviceId, temperature, humidity, light, occupied, null, 0);
        addCandidate(candidates, current, safeDeviceId, temperature, humidity, light, occupied, "HUMIDIFIER_ON", 0.2);
        addCandidate(candidates, current, safeDeviceId, temperature, humidity, light, occupied, "FAN_ON", 0.15);
        addCandidate(candidates, current, safeDeviceId, temperature, humidity, light, occupied, "LIGHT_ON", 0.12);
        addCombinedCandidate(candidates, current, safeDeviceId, temperature, humidity, light, occupied,
                "HUMIDIFIER+LIGHT", true, false, true, 0.32);
        addCombinedCandidate(candidates, current, safeDeviceId, temperature, humidity, light, occupied,
                "FAN+LIGHT", false, true, true, 0.27);
        candidates.sort((left, right) -> Double.compare(
                number(String.valueOf(left.get("score")), 999),
                number(String.valueOf(right.get("score")), 999)));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("model", MODEL_VERSION);
        result.put("current", values(temperature, humidity, light));
        result.put("candidates", candidates);
        result.put("recommended", candidates.get(0));
        result.put("basis", "数据驱动状态转移模型 + 舒适区间评分 + 动作成本惩罚");
        result.put("sampleCount", current.sampleCount);
        result.put("qualityLevel", current.sampleCount >= 100 ? "usable" : "demo-small-sample");
        if (current.sampleCount < 100) {
            result.put("qualityWarning", "样本较少，候选评分用于演示，建议持续采集真实动作前后数据");
        }
        return result;
    }

    private void addCandidate(List<Map<String, Object>> candidates, ModelData model,
                              String deviceId, double temperature, double humidity,
                              double light, boolean occupancy, String command, double cost) {
        Map<String, Object> prediction = predictValues(model, temperature, humidity, light,
                occupancy,
                "HUMIDIFIER_ON".equals(command),
                "FAN_ON".equals(command),
                "LIGHT_ON".equals(command));
        double score = comfortDistance(prediction) + cost;
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("action", command == null ? "OBSERVE" : command);
        item.put("predicted", prediction);
        item.put("comfortScore", round(Math.max(0, 100 - comfortDistance(prediction) * 25)));
        item.put("costPenalty", cost);
        item.put("score", round(score));
        candidates.add(item);
    }

    private void addCombinedCandidate(List<Map<String, Object>> candidates, ModelData model,
                                      String deviceId, double temperature, double humidity,
                                      double light, boolean occupancy, String action,
                                      boolean humidifier, boolean fan, boolean lamp, double cost) {
        Map<String, Object> prediction = predictValues(model, temperature, humidity, light,
                occupancy, humidifier, fan, lamp);
        double score = comfortDistance(prediction) + cost;
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("action", action);
        item.put("predicted", prediction);
        item.put("comfortScore", round(Math.max(0, 100 - comfortDistance(prediction) * 25)));
        item.put("costPenalty", cost);
        item.put("score", round(score));
        candidates.add(item);
    }

    private Map<String, Object> predictFromValues(String deviceId, double temperature,
                                                  double humidity, double light,
                                                  boolean occupancy, String actionType) {
        ModelData current = requireModel();
        String command = actionType == null ? "" : actionType.trim().toUpperCase();
        Map<String, Object> predicted = predictValues(current, temperature, humidity, light,
                occupancy,
                command.contains("HUMIDIFIER"),
                command.contains("FAN"),
                command.contains("LIGHT"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("model", MODEL_VERSION);
        result.put("deviceId", deviceId);
        result.put("actionType", command.isEmpty() ? null : command);
        result.put("current", values(temperature, humidity, light));
        result.put("predicted", predicted);
        result.put("confidence", confidence(current));
        result.put("sampleCount", current.sampleCount);
        result.put("metrics", status());
        result.put("basis", "时间顺序切分的动作条件线性状态转移模型");
        return result;
    }

    private Map<String, Object> predictValues(ModelData model, double temperature,
                                              double humidity, double light, boolean occupied,
                                              boolean humidifier, boolean fan, boolean lamp) {
        double[] features = normalizedFeatures(temperature, humidity, light, occupied,
                humidifier, fan, lamp);
        double predictedTemp = dot(model.temperatureCoefficients, features) * TEMP_SCALE;
        double predictedHumidity = dot(model.humidityCoefficients, features) * HUMIDITY_SCALE;
        double predictedLight = dot(model.lightCoefficients, features) * LIGHT_SCALE;
        return values(
                clamp(predictedTemp, 0, 50),
                clamp(predictedHumidity, 0, 100),
                clamp(predictedLight, 0, 2000));
    }

    private double[] normalizedFeatures(double temperature, double humidity, double light,
                                        boolean occupied, boolean humidifier, boolean fan,
                                        boolean lamp) {
        return new double[]{
                1.0,
                temperature / TEMP_SCALE,
                humidity / HUMIDITY_SCALE,
                light / LIGHT_SCALE,
                occupied ? 1.0 : 0.0,
                humidifier ? 1.0 : 0.0,
                fan ? 1.0 : 0.0,
                lamp ? 1.0 : 0.0,
        };
    }

    private double[] features(Sample sample) {
        return normalizedFeatures(sample.temperature, sample.humidity, sample.light,
                sample.occupancy, sample.humidifier, sample.fan, sample.lamp);
    }

    private List<Sample> buildSamples(String deviceId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select id,temperature,humidity,light,create_time from b_environment " +
                        "where device_id=? order by create_time asc,id asc",
                deviceId);
        List<Sample> samples = new ArrayList<>();
        for (int index = 0; index < rows.size() - 1; index++) {
            Map<String, Object> current = rows.get(index);
            Map<String, Object> next = rows.get(index + 1);
            Sample sample = new Sample();
            sample.temperature = number(value(current, "temperature"), 25);
            sample.humidity = number(value(current, "humidity"), 50);
            sample.light = number(value(current, "light"), 300);
            sample.nextTemperature = number(value(next, "temperature"), sample.temperature);
            sample.nextHumidity = number(value(next, "humidity"), sample.humidity);
            sample.nextLight = number(value(next, "light"), sample.light);
            sample.occupancy = occupancyBetween(deviceId, String.valueOf(value(current, "create_time")),
                    String.valueOf(value(next, "create_time")));
            ActionFlags actions = actionsBetween(deviceId, String.valueOf(value(current, "create_time")),
                    String.valueOf(value(next, "create_time")));
            sample.humidifier = actions.humidifier;
            sample.fan = actions.fan;
            sample.lamp = actions.lamp;
            samples.add(sample);
        }
        return samples;
    }

    private boolean occupancyBetween(String deviceId, String start, String end) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "select context_json from b_physical_decision where device_id=? " +
                            "and create_time > ? and create_time <= ? order by create_time desc limit 1",
                    deviceId, start, end);
            if (rows.isEmpty() || rows.get(0).get("context_json") == null) {
                return true;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> context = objectMapper.readValue(
                    String.valueOf(rows.get(0).get("context_json")), Map.class);
            Object occupancy = context.get("occupancy");
            return occupancy == null || Boolean.parseBoolean(String.valueOf(occupancy));
        } catch (Exception e) {
            return true;
        }
    }

    private ActionFlags actionsBetween(String deviceId, String start, String end) {
        ActionFlags flags = new ActionFlags();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select distinct command_type from b_device_action where device_id=? " +
                        "and create_time > ? and create_time <= ?",
                deviceId, start, end);
        for (Map<String, Object> row : rows) {
            String command = String.valueOf(row.get("command_type"));
            flags.humidifier = flags.humidifier || command.contains("HUMIDIFIER");
            flags.fan = flags.fan || command.contains("FAN");
            flags.lamp = flags.lamp || command.contains("LIGHT");
        }
        return flags;
    }

    private double[] ridge(double[][] matrix, double[] targets) {
        int size = matrix[0].length;
        double[][] normal = new double[size][size + 1];
        for (int left = 0; left < size; left++) {
            for (int right = 0; right < size; right++) {
                double sum = 0;
                for (double[] row : matrix) {
                    sum += row[left] * row[right];
                }
                normal[left][right] = sum + (left == right && left > 0 ? RIDGE_LAMBDA : 0);
            }
            double targetSum = 0;
            for (int row = 0; row < matrix.length; row++) {
                targetSum += matrix[row][left] * targets[row];
            }
            normal[left][size] = targetSum;
        }
        for (int pivot = 0; pivot < size; pivot++) {
            int best = pivot;
            for (int row = pivot + 1; row < size; row++) {
                if (Math.abs(normal[row][pivot]) > Math.abs(normal[best][pivot])) {
                    best = row;
                }
            }
            double[] swap = normal[pivot];
            normal[pivot] = normal[best];
            normal[best] = swap;
            double divisor = normal[pivot][pivot];
            if (Math.abs(divisor) < 1e-9) {
                divisor = 1e-9;
            }
            for (int col = pivot; col <= size; col++) {
                normal[pivot][col] /= divisor;
            }
            for (int row = 0; row < size; row++) {
                if (row == pivot) continue;
                double factor = normal[row][pivot];
                for (int col = pivot; col <= size; col++) {
                    normal[row][col] -= factor * normal[pivot][col];
                }
            }
        }
        double[] coefficients = new double[size];
        for (int index = 0; index < size; index++) {
            coefficients[index] = normal[index][size];
        }
        return coefficients;
    }

    private void evaluate(ModelData model, List<Sample> testSamples) {
        double targetTempMae = 0;
        double targetHumidityMae = 0;
        double targetLightMae = 0;
        double tempSquared = 0;
        double humiditySquared = 0;
        double lightSquared = 0;
        double baselineTempMae = 0;
        double baselineHumidityMae = 0;
        double baselineLightMae = 0;
        for (Sample sample : testSamples) {
            Map<String, Object> predicted = predictValues(model, sample.temperature,
                    sample.humidity, sample.light, sample.occupancy,
                    sample.humidifier, sample.fan, sample.lamp);
            double tempError = Math.abs(number(predicted.get("temperature"), sample.temperature)
                    - sample.nextTemperature);
            double humidityError = Math.abs(number(predicted.get("humidity"), sample.humidity)
                    - sample.nextHumidity);
            double lightError = Math.abs(number(predicted.get("light"), sample.light)
                    - sample.nextLight);
            targetTempMae += tempError;
            targetHumidityMae += humidityError;
            targetLightMae += lightError;
            tempSquared += tempError * tempError;
            humiditySquared += humidityError * humidityError;
            lightSquared += lightError * lightError;
            baselineTempMae += Math.abs(sample.temperature - sample.nextTemperature);
            baselineHumidityMae += Math.abs(sample.humidity - sample.nextHumidity);
            baselineLightMae += Math.abs(sample.light - sample.nextLight);
        }
        int count = Math.max(1, testSamples.size());
        model.temperatureMae = round(targetTempMae / count);
        model.humidityMae = round(targetHumidityMae / count);
        model.lightMae = round(targetLightMae / count);
        model.temperatureRmse = round(Math.sqrt(tempSquared / count));
        model.humidityRmse = round(Math.sqrt(humiditySquared / count));
        model.lightRmse = round(Math.sqrt(lightSquared / count));
        model.baselineTemperatureMae = round(baselineTempMae / count);
        model.baselineHumidityMae = round(baselineHumidityMae / count);
        model.baselineLightMae = round(baselineLightMae / count);
    }

    private void persist(ModelData data) {
        try {
            File file = new File(modelPath);
            File parent = file.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, data);
        } catch (Exception e) {
            throw new IllegalStateException("保存 env-state-v2 模型失败: " + e.getMessage(), e);
        }
    }

    private ModelData requireModel() {
        ModelData current = model;
        if (current == null) {
            throw new IllegalArgumentException("env-state-v2 尚未训练，请先执行训练");
        }
        return current;
    }

    private EnvironmentData latestEnvironment(String deviceId) {
        try {
            List<EnvironmentData> rows = environmentService.list(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<EnvironmentData>()
                            .eq("device_id", deviceId)
                            .orderByDesc("create_time", "id")
                            .last("limit 1"));
            return rows == null || rows.isEmpty() ? null : rows.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    private String resolveDeviceId() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select device_id from b_environment where device_id is not null " +
                        "order by id desc limit 1");
        return rows.isEmpty() ? DEFAULT_DEVICE_ID : String.valueOf(rows.get(0).get("device_id"));
    }

    private double confidence(ModelData model) {
        return round(Math.min(0.94, 0.5 + Math.min(model.sampleCount, 30) * 0.012));
    }

    private double comfortDistance(Map<String, Object> predicted) {
        double temperature = number(predicted.get("temperature"), 25);
        double humidity = number(predicted.get("humidity"), 50);
        double light = number(predicted.get("light"), 300);
        return Math.abs(temperature - 25.5) / 8
                + Math.abs(humidity - 50) / 18
                + Math.abs(light - 450) / 500;
    }

    private Map<String, Object> values(double temperature, double humidity, double light) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("temperature", round(temperature));
        values.put("humidity", round(humidity));
        values.put("light", Math.round(light));
        return values;
    }

    private Map<String, Object> metrics(double mae, double rmse, double baselineMae) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mae", mae);
        result.put("rmse", rmse);
        result.put("baselineMae", baselineMae);
        result.put("improved", baselineMae > 0 && mae < baselineMae);
        return result;
    }

    private double dot(double[] coefficients, double[] features) {
        double result = 0;
        for (int index = 0; index < coefficients.length; index++) {
            result += coefficients[index] * features[index];
        }
        return result;
    }

    private Object value(Map<String, Object> row, String key) {
        if (row.containsKey(key)) return row.get(key);
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
        }
        return null;
    }

    private double number(Object value, double fallback) {
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return fallback;
        }
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }

    private static class Sample {
        private double temperature;
        private double humidity;
        private double light;
        private double nextTemperature;
        private double nextHumidity;
        private double nextLight;
        private boolean occupancy;
        private boolean humidifier;
        private boolean fan;
        private boolean lamp;
    }

    private static class ActionFlags {
        private boolean humidifier;
        private boolean fan;
        private boolean lamp;
    }

    public static class ModelData {
        public String version;
        public String deviceId;
        public String trainedAt;
        public int sampleCount;
        public int trainCount;
        public int testCount;
        public List<String> featureNames = Collections.emptyList();
        public double[] temperatureCoefficients;
        public double[] humidityCoefficients;
        public double[] lightCoefficients;
        public double temperatureMae;
        public double humidityMae;
        public double lightMae;
        public double temperatureRmse;
        public double humidityRmse;
        public double lightRmse;
        public double baselineTemperatureMae;
        public double baselineHumidityMae;
        public double baselineLightMae;
    }
}
