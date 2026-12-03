package cn.iocoder.yudao.module.mate.service.trade;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.MemberPlanConfigMapper;
import cn.iocoder.yudao.module.mate.enums.trade.MemberPackageEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 会员套餐目录：以后台「运营配置」写入 infra_config 的 mate.member.plan.* 为准。
 * 后台改完价格/天数/名称，H5 会员中心刷新即可看到；读不到或格式坏了才退回 MemberPackageEnum 的默认值。
 */
@Slf4j
@Service
public class MemberPlanService {

    private static final String KEY_MONTHLY = "mate.member.plan.monthly";
    private static final String KEY_QUARTERLY = "mate.member.plan.quarterly";
    private static final String KEY_ANNUAL = "mate.member.plan.annual";

    @Resource
    private MemberPlanConfigMapper planConfigMapper;

    public record Plan(Integer packageId, String planId, String name, Integer days, Integer months,
                       BigDecimal price, BigDecimal originalPrice, String tag) {
    }

    /** 三档套餐，顺序固定：月卡 → 季卡 → 年卡 */
    public List<Plan> listPlans() {
        Map<String, String> configs = loadConfigs();
        return Arrays.stream(MemberPackageEnum.values())
                .map(pkg -> build(pkg, configs.get(keyOf(pkg))))
                .toList();
    }

    public Plan get(Integer packageId) {
        return listPlans().stream()
                .filter(plan -> Objects.equals(plan.packageId(), packageId))
                .findFirst()
                .orElse(null);
    }

    public Plan getByPlanId(String planId) {
        Integer packageId = packageIdOf(planId);
        return packageId == null ? null : get(packageId);
    }

    public Integer packageIdOf(String planId) {
        return switch (String.valueOf(planId).toLowerCase()) {
            case "monthly", "1" -> 1;
            case "quarterly", "2" -> 2;
            case "annual", "3" -> 3;
            default -> null;
        };
    }

    public String planIdOf(Integer packageId) {
        MemberPackageEnum pkg = MemberPackageEnum.of(packageId);
        return pkg == null ? null : switch (pkg) {
            case BASIC -> "monthly";
            case PRO -> "quarterly";
            case YEAR -> "annual";
        };
    }

    private Map<String, String> loadConfigs() {
        Map<String, String> result = new HashMap<>();
        try {
            List<Map<String, Object>> rows = planConfigMapper.selectPlanConfigs();
            for (Map<String, Object> row : rows) {
                Object key = row.get("configKey");
                Object value = row.get("configValue");
                if (key != null && value != null) {
                    result.put(String.valueOf(key), String.valueOf(value));
                }
            }
        } catch (Exception e) {
            log.warn("[loadConfigs][会员套餐配置读取失败，回退默认值]", e);
        }
        return result;
    }

    private Plan build(MemberPackageEnum pkg, String rawValue) {
        String name = pkg.getName();
        int days = pkg.getMonths() * 30;
        BigDecimal price = pkg.getPrice();
        BigDecimal originalPrice = null;
        String tag = "";
        if (StrUtil.isNotBlank(rawValue)) {
            try {
                JSONObject json = JSONUtil.parseObj(rawValue);
                name = StrUtil.blankToDefault(json.getStr("name"), name);
                Integer configDays = json.getInt("days");
                if (configDays != null && configDays > 0) {
                    days = configDays;
                }
                BigDecimal configPrice = json.getBigDecimal("price");
                if (configPrice != null && configPrice.compareTo(BigDecimal.ZERO) > 0) {
                    price = configPrice;
                }
                originalPrice = json.getBigDecimal("originalPrice");
                tag = StrUtil.blankToDefault(json.getStr("tag"), "");
            } catch (Exception e) {
                log.warn("[build][套餐配置格式错误 key={} value={}]", keyOf(pkg), rawValue);
            }
        }
        int months = Math.max(1, (int) Math.round(days / 30.0));
        return new Plan(pkg.getPackageId(), planIdOf(pkg.getPackageId()), name, days, months,
                price, originalPrice, tag);
    }

    private String keyOf(MemberPackageEnum pkg) {
        return switch (pkg) {
            case BASIC -> KEY_MONTHLY;
            case PRO -> KEY_QUARTERLY;
            case YEAR -> KEY_ANNUAL;
        };
    }
}
