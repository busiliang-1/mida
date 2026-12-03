package cn.iocoder.yudao.module.mate.service.im.validator;

import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletTransferDO;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletTransferMapper;
import cn.iocoder.yudao.module.mate.enums.im.ImCardTypeEnum;
import cn.iocoder.yudao.module.mate.enums.trade.TransferStatusEnum;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.im.CardValidator;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_OWNER_MISMATCH;

/**
 * 收款成功卡片（cardType=4，bizNo=transferNo）。
 * 只有收款方能把已入账的转账渲染成这张卡；付款方看到的是「来自某某的 ¥xx，已收款」。
 */
@Component
public class TransferReceiptCardValidator implements CardValidator {

    @Resource
    private WalletTransferMapper transferMapper;

    @Resource
    private AuthService authService;

    @Override
    public boolean supports(Integer cardType) {
        return Objects.equals(ImCardTypeEnum.TRANSFER_RECEIPT.getType(), cardType);
    }

    @Override
    public void validate(Integer cardType, String bizNo, Long senderId) {
        WalletTransferDO transfer = transferMapper.selectByNo(bizNo);
        if (transfer == null
                || !Objects.equals(transfer.getPayeeId(), senderId)
                || !Objects.equals(transfer.getStatus(), TransferStatusEnum.SETTLED.getStatus())) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
    }

    @Override
    public Map<String, Object> render(Integer cardType, String bizNo) {
        WalletTransferDO transfer = transferMapper.selectByNo(bizNo);
        if (transfer == null || !Objects.equals(transfer.getStatus(), TransferStatusEnum.SETTLED.getStatus())) {
            return null;
        }
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("cardType", ImCardTypeEnum.TRANSFER_RECEIPT.getType());
        card.put("bizNo", transfer.getTransferNo());
        card.put("amount", transfer.getAmount());
        card.put("payeeId", transfer.getPayeeId());
        card.put("payeeNickname", nicknameOf(transfer.getPayeeId()));
        card.put("payerId", transfer.getPayerId());
        // 「来自某某的 ¥xx」里的某某是付款方，不能拿收款方昵称顶替
        card.put("payerNickname", nicknameOf(transfer.getPayerId()));
        card.put("status", transfer.getStatus());
        card.put("statusText", "已收款");
        card.put("createTime", transfer.getCreateTime());
        return card;
    }

    private String nicknameOf(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUserDO user = authService.getUser(userId);
        return user == null ? null : user.getNickname();
    }
}
