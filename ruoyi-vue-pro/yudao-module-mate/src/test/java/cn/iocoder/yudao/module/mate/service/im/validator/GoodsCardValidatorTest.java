package cn.iocoder.yudao.module.mate.service.im.validator;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.goods.GoodsItemDO;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsItemMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsOrderMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * 二手卡片归属校验：只有卖家本人或真实下过单的买家能发；已下架/不存在的商品一律 1004。
 */
@ExtendWith(MockitoExtension.class)
class GoodsCardValidatorTest {

    private static final Long GOODS_ID = 9001L;
    private static final Long SELLER = 21L;
    private static final Long BUYER = 22L;
    private static final Long STRANGER = 23L;

    @Mock
    private GoodsItemMapper goodsItemMapper;
    @Mock
    private GoodsOrderMapper goodsOrderMapper;

    @InjectMocks
    private GoodsCardValidator validator;

    private GoodsItemDO goods(int status) {
        return GoodsItemDO.builder().goodsId(GOODS_ID).sellerId(SELLER).title("九成新教材")
                .category("教材").price(new BigDecimal("39.90")).status(status)
                .images(List.of("goods/cover-1.jpg", "goods/cover-2.jpg")).build();
    }

    @Test
    void sellerCanSendOnSaleCard() {
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(0));

        validator.validate(3, String.valueOf(GOODS_ID), SELLER);
    }

    @Test
    void buyerWithOrderCanSendCard() {
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(1));
        when(goodsOrderMapper.countByGoodsAndBuyer(GOODS_ID, BUYER)).thenReturn(1L);

        validator.validate(3, String.valueOf(GOODS_ID), BUYER);
    }

    @Test
    void strangerWithoutOrderRejected() {
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(0));
        when(goodsOrderMapper.countByGoodsAndBuyer(GOODS_ID, STRANGER)).thenReturn(0L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validate(3, String.valueOf(GOODS_ID), STRANGER));

        assertEquals(1004, ex.getCode());
    }

    @Test
    void offShelfGoodsRejected() {
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(3));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validate(3, String.valueOf(GOODS_ID), SELLER));

        assertEquals(1004, ex.getCode());
    }

    @Test
    void missingOrMalformedBizNoRejectedWithout500() {
        ServiceException missing = assertThrows(ServiceException.class,
                () -> validator.validate(3, "99999", SELLER));
        assertEquals(1004, missing.getCode());

        // 非数字 bizNo 不能抛 NumberFormatException，统一 1004
        ServiceException malformed = assertThrows(ServiceException.class,
                () -> validator.validate(3, "GOODS-X", SELLER));
        assertEquals(1004, malformed.getCode());
    }

    @Test
    void renderUsesLiveDataNotClientSnapshot() {
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(2));

        Map<String, Object> card = validator.render(3, String.valueOf(GOODS_ID));

        assertEquals(3, card.get("cardType"));
        assertEquals("九成新教材", card.get("title"));
        assertEquals(new BigDecimal("39.90"), card.get("price"));
        assertEquals("goods/cover-1.jpg", card.get("coverImage"));
        assertEquals(2, card.get("status"));
        assertEquals("已完成", card.get("statusText"));
        assertEquals(SELLER, card.get("sellerId"));
    }

    @Test
    void renderMissingGoodsReturnsNull() {
        assertNull(validator.render(3, "99999"));
        assertNull(validator.render(3, "GOODS-X"));
    }
}
