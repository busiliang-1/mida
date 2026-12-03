package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.dal.dataobject.goods.GoodsItemDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.moment.MomentPostDO;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsItemMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.moment.MomentPostMapper;
import cn.iocoder.yudao.module.mate.service.goods.GoodsService;
import cn.iocoder.yudao.module.mate.service.match.DemandService;
import cn.iocoder.yudao.module.mate.service.moment.MomentPostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 管理后台 - 内容管理（需求 / 动态 / 二手）。
 * 后台补的是"运营兜底"能力：能改错字、能强制改状态、能把违规内容摘下来，不用登录用户账号去操作。
 */
@Tag(name = "管理后台 - 内容管理")
@RestController
@RequestMapping("/api/v1/admin")
@Validated
public class AdminContentController {

    private static final int RESOURCE_NOT_EXISTS = 1004001;

    @Resource
    private MateDemandMapper mateDemandMapper;
    @Resource
    private MomentPostMapper momentPostMapper;
    @Resource
    private GoodsItemMapper goodsItemMapper;
    @Resource
    private DemandService demandService;
    @Resource
    private MomentPostService momentPostService;
    @Resource
    private GoodsService goodsService;
    @Resource
    private SysUserMapper sysUserMapper;

    // ==================== 需求 ====================

    public record DemandUpdateReqVO(String title, String description, LocalDateTime startTime,
                                    LocalDateTime endTime, String locationName, Integer needCount,
                                    Integer status) {}

    @PutMapping("/demands/{id}")
    @Operation(summary = "编辑需求（运营兜底：改文案 / 改时间 / 改状态）")
    @PreAuthorize("@ss.hasPermission('mate:demand:update')")
    public CommonResult<Boolean> updateDemand(@PathVariable("id") Long id,
                                              @RequestBody DemandUpdateReqVO reqVO) {
        MateDemandDO exists = mateDemandMapper.selectById(id);
        if (exists == null) {
            throw exception(new cn.iocoder.yudao.framework.common.exception.ErrorCode(
                    RESOURCE_NOT_EXISTS, "需求不存在"));
        }
        MateDemandDO patch = new MateDemandDO();
        patch.setDemandId(id);
        patch.setTitle(reqVO.title());
        patch.setDescription(reqVO.description());
        patch.setStartTime(reqVO.startTime());
        patch.setEndTime(reqVO.endTime());
        patch.setLocationName(reqVO.locationName());
        patch.setNeedCount(reqVO.needCount());
        patch.setStatus(reqVO.status());
        mateDemandMapper.updateById(patch);
        return success(true);
    }

    @DeleteMapping("/demands/{id}")
    @Operation(summary = "删除/下架需求（用户端立即不可见，数据留痕）")
    @PreAuthorize("@ss.hasPermission('mate:demand:delete')")
    public CommonResult<Boolean> deleteDemand(@PathVariable("id") Long id) {
        demandService.takedownDemand(id, "管理员后台删除");
        return success(true);
    }

    // ==================== 动态 ====================

    public record MomentUpdateReqVO(String content) {}

    @PutMapping("/moments/{id}")
    @Operation(summary = "编辑动态内容")
    @PreAuthorize("@ss.hasPermission('mate:moment:update')")
    public CommonResult<Boolean> updateMoment(@PathVariable("id") Long id,
                                              @RequestBody MomentUpdateReqVO reqVO) {
        MomentPostDO exists = momentPostMapper.selectById(id);
        if (exists == null) {
            throw exception(new cn.iocoder.yudao.framework.common.exception.ErrorCode(
                    RESOURCE_NOT_EXISTS, "动态不存在"));
        }
        MomentPostDO patch = new MomentPostDO();
        patch.setPostId(id);
        patch.setContent(reqVO.content());
        momentPostMapper.updateById(patch);
        return success(true);
    }

    @DeleteMapping("/moments/{id}")
    @Operation(summary = "删除/下架动态（用户端立即不可见）")
    @PreAuthorize("@ss.hasPermission('mate:moment:delete')")
    public CommonResult<Boolean> deleteMoment(@PathVariable("id") Long id) {
        momentPostService.takedown(id, "管理员后台删除");
        return success(true);
    }

    // ==================== 二手商品 ====================

    public record GoodsRowVO(Long goodsId, Long sellerId, String sellerNickname, String title, String category,
                             BigDecimal price, Integer status, String imageUrl, LocalDateTime createTime) {}

    @GetMapping("/goods/page")
    @Operation(summary = "二手商品列表（游标，支持标题模糊与状态筛选）")
    @PreAuthorize("@ss.hasPermission('mate:goods:query')")
    public CommonResult<cn.iocoder.yudao.module.mate.framework.web.CursorResult<GoodsRowVO>> goodsPage(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        int safeSize = Math.min(Math.max(size == null ? 20 : size, 1), 100);
        Long beforeId = (cursor == null || cursor.isBlank()) ? null : Long.valueOf(cursor);
        var wrapper = new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<GoodsItemDO>()
                .like(org.apache.commons.lang3.StringUtils.isNotBlank(keyword), GoodsItemDO::getTitle, keyword)
                .eq(status != null, GoodsItemDO::getStatus, status)
                .lt(beforeId != null, GoodsItemDO::getGoodsId, beforeId)
                .orderByDesc(GoodsItemDO::getGoodsId)
                .last("limit " + (safeSize + 1));
        List<GoodsItemDO> rows = goodsItemMapper.selectList(wrapper);
        boolean hasMore = rows.size() > safeSize;
        if (hasMore) {
            rows = rows.subList(0, safeSize);
        }
        List<GoodsRowVO> list = rows.stream().map(g -> new GoodsRowVO(g.getGoodsId(), g.getSellerId(),
                nickname(g.getSellerId()),
                g.getTitle(), g.getCategory(), g.getPrice(), g.getStatus(),
                g.getImages() == null || g.getImages().isEmpty() ? null : g.getImages().get(0),
                g.getCreateTime())).toList();
        String nextCursor = hasMore && !rows.isEmpty()
                ? String.valueOf(rows.get(rows.size() - 1).getGoodsId()) : null;
        return success(cn.iocoder.yudao.module.mate.framework.web.CursorResult.of(
                new cn.iocoder.yudao.module.mate.framework.web.CursorPage<>(list, nextCursor, hasMore)));
    }

    public record GoodsUpdateReqVO(String title, BigDecimal price, String description, Integer status) {}

    @PutMapping("/goods/{id}")
    @Operation(summary = "编辑二手商品（标题 / 价格 / 描述 / 状态）")
    @PreAuthorize("@ss.hasPermission('mate:goods:update')")
    public CommonResult<Boolean> updateGoods(@PathVariable("id") Long id,
                                             @RequestBody GoodsUpdateReqVO reqVO) {
        GoodsItemDO exists = goodsItemMapper.selectById(id);
        if (exists == null) {
            throw exception(new cn.iocoder.yudao.framework.common.exception.ErrorCode(
                    RESOURCE_NOT_EXISTS, "商品不存在"));
        }
        GoodsItemDO patch = new GoodsItemDO();
        patch.setGoodsId(id);
        patch.setTitle(reqVO.title());
        patch.setPrice(reqVO.price());
        patch.setDescription(reqVO.description());
        patch.setStatus(reqVO.status());
        goodsItemMapper.updateById(patch);
        return success(true);
    }

    @DeleteMapping("/goods/{id}")
    @Operation(summary = "删除/下架二手商品")
    @PreAuthorize("@ss.hasPermission('mate:goods:delete')")
    public CommonResult<Boolean> deleteGoods(@PathVariable("id") Long id) {
        goodsService.takedown(id, "管理员后台删除");
        return success(true);
    }

    private String nickname(Long userId) {
        if (userId == null) return null;
        SysUserDO user = sysUserMapper.selectById(userId);
        return user == null ? null : user.getNickname();
    }
}
