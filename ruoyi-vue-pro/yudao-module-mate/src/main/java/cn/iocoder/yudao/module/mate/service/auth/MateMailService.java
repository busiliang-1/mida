package cn.iocoder.yudao.module.mate.service.auth;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

import java.util.Properties;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_EMAIL_SEND_FAILED;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_MAIL_NOT_CONFIGURED;

/**
 * QQ 邮箱验证码发送。使用真实 SMTP，配置缺失时直接报错，不回落成日志验证码。
 */
@Service
@Slf4j
public class MateMailService {

    @Value("${mida.mail.host:}")
    private String host;
    @Value("${mida.mail.port:465}")
    private int port;
    @Value("${mida.mail.username:}")
    private String username;
    @Value("${mida.mail.password:}")
    private String password;
    @Value("${mida.mail.from:}")
    private String from;
    @Value("${mida.mail.ssl-enable:true}")
    private boolean sslEnable;

    public void sendLoginCode(String email, String code) {
        String sender = StrUtil.blankToDefault(from, username);
        if (StrUtil.isBlank(host) || StrUtil.isBlank(username)
                || StrUtil.isBlank(password) || StrUtil.isBlank(sender)) {
            throw exception(AUTH_MAIL_NOT_CONFIGURED);
        }
        try {
            JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
            mailSender.setHost(host);
            mailSender.setPort(port);
            mailSender.setUsername(username);
            mailSender.setPassword(password);
            mailSender.setDefaultEncoding("UTF-8");
            Properties props = mailSender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.ssl.enable", String.valueOf(sslEnable));
            props.put("mail.smtp.starttls.enable", "false");
            props.put("mail.smtp.connectiontimeout", "10000");
            props.put("mail.smtp.timeout", "10000");
            props.put("mail.smtp.writetimeout", "10000");

            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(sender);
            message.setTo(email);
            message.setSubject("【觅搭】QQ邮箱登录验证码");
            message.setText("你的登录验证码是 " + code + "，5 分钟内有效。\n"
                    + "若非本人操作，请忽略本邮件。");
            mailSender.send(message);
            log.info("[sendLoginCode] 已发送登录验证码到 {}", maskEmail(email));
        } catch (MailException ex) {
            log.error("[sendLoginCode] 发送登录验证码失败，收件人={}", maskEmail(email), ex);
            throw exception(AUTH_EMAIL_SEND_FAILED);
        }
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String name = email.substring(0, at);
        String masked = name.length() <= 2 ? name.substring(0, 1) + "***" : name.substring(0, 2) + "***";
        return masked + email.substring(at);
    }
}
