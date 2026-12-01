package cn.iocoder.yudao.module.mate.service.im.validator;

import cn.iocoder.yudao.module.mate.dal.dataobject.goods.GoodsItemDO;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsItemMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsOrderMapper;
import cn.iocoder.yudao.module.mate.enums.goods.GoodsStatusEnum;
import cn.iocoder.yudao.module.mate.enums.im.ImCardTypeEnum;
import cn.iocoder.yudao.module.mate.service.im.CardValidator;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_OWNER_MISMATCH;

/**
 * 二手卡片校验器（cardType=3，bizNo=goodsId）。
 * 归属：卖家本人，或对该商品下过单的买家才能发这张卡；状态：已下架的商品不再允许发新卡（历史卡片仍正常展示）。
 * 与转账卡同理，渲染时按 goodsId 实时查库，不接受客户端传来的标题/价格快照，防止伪造。
 */
@Component
public class GoodsCardValidator implements CardValidator {

    /** 允许发卡的商品状态：在售、已锁定、已完成（已下架不再发新卡） */
    private static final Set<Integer> SENDABLE_STATUS = Set.of(
            GoodsStatusEnum.ON_SALE.getStatus(), GoodsStatusEnum.LOCKED.getStatus(),
            GoodsStatusEnum.SOLD.getStatus());

    @Resource
    private GoodsItemMapper goodsItemMapper;
    @Resource
    private GoodsOrderMapper goodsOrderMapper;

    @Override
    public boolean supports(Integer cardType) {
        return Objects.equals(ImCardTypeEnum.GOODS.getType(), cardType);
    }

    @Override
    public void validate(Integer cardType, String bizNo, Long senderId) {
        GoodsItemDO goods = load(bizNo);
        if (goods == null || !SENDABLE_STATUS.contains(goods.getStatus())) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
        if (Objects.equals(goods.getSellerId(), senderId)) {
            return;
        }
        // 买家：必须对该商品真实下过单，陌生人不能凭 goodsId 猜着发卡
        Long orderCount = goodsOrderMapper.countByGoodsAndBuyer(goods.getGoodsId(), senderId);
        if (orderCount == null || orderCount == 0) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
    }

    @Override
    public Map<String, Object> render(Integer cardType, String bizNo) {
        GoodsItemDO goods = load(bizNo);
        if (goods == null) {
            return null;
        }
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("cardType", ImCardTypeEnum.GOODS.getType());
        card.put("bizNo", String.valueOf(goods.getGoodsId()));
        card.put("title", goods.getTitle());
        card.put("price", goods.getPrice());
        card.put("category", goods.getCategory());
        card.put("coverImage", coverOf(goods.getImages()));
        card.put("status", goods.getStatus());
        GoodsStatusEnum statusEnum = GoodsStatusEnum.of(goods.getStatus());
        card.put("statusText", statusEnum == null ? null : statusEnum.getName());
        card.put("sellerId", goods.getSellerId());
        card.put("createTime", goods.getCreateTime());
        return card;
    }

    /** 首图作封面；无图返回 null，由客户端降级为纯文字卡片 */
    private String coverOf(List<String> images) {
        return images == null || images.isEmpty() ? null : images.get(0);
    }

    /** bizNo 非法（非数字/超长）不抛 500，统一按"单据不存在"处理 */
    private GoodsItemDO load(String bizNo) {
        if (bizNo == null || bizNo.isBlank()) {
            return null;
        }
        try {
            return goodsItemMapper.selectById(Long.valueOf(bizNo));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
