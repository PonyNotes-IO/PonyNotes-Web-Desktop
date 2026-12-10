package com.ruoyi.web.controller.system;


import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.web.model.EmailRequest;
import com.ruoyi.web.model.SmsRequest;
import com.ruoyi.web.service.EmailService;
import com.ruoyi.web.service.SmsService;
import com.ruoyi.web.service.VerifyGuard;
import com.ruoyi.web.util.ClientIpUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.concurrent.TimeUnit;

/**
 * 验证码控制器
 *
 * 匿名入口，四个方法都会真实触发下游（阿里云短信按条计费 / 企业邮箱发信）。
 * 发送侧统一走 VerifyGuard 做「同目标冷却 + 同目标日上限 + 同 IP 日上限」，
 * 校验侧在 Service 层做失败计数（与 /api/loginWithCode 共用同一份计数）。
 */
@RestController
@RequestMapping("/verify")
public class VerifyController {

    @Autowired
    private SmsService smsService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @Autowired
    private VerifyGuard verifyGuard;

    // 验证码有效期 5分钟
    private static final long VERIFY_CODE_EXPIRE = 5;

    /**
     * 发送短信验证码
     */

    @Anonymous     
    @PostMapping(value ="/sendSmsCode", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult sendSmsCode(@RequestBody SmsRequest smsRequest, HttpServletRequest request) {
        String phoneNumber = smsRequest.getPhoneNumber();

        String rejected = verifyGuard.checkSend(VerifyGuard.SCENE_SMS, phoneNumber, ClientIpUtils.resolve(request));
        if (rejected != null) {
            return AjaxResult.error(rejected);
        }

        // 生成验证码
        String verifyCode = smsService.generateVerifyCode();
        
        // 发送短信
        boolean success = smsService.sendVerifyCode(phoneNumber, verifyCode);
        
        if (success) {
            // 存储验证码到Redis，设置过期时间
            String key = "sms:verify:" + phoneNumber;
            redisTemplate.opsForValue().set(key, verifyCode, VERIFY_CODE_EXPIRE, TimeUnit.MINUTES);
            verifyGuard.markSent(VerifyGuard.SCENE_SMS, phoneNumber);
            return AjaxResult.success("短信验证码发送成功");
        }
        
        return AjaxResult.error("短信验证码发送失败");
    }

    /**
     * 验证短信验证码
     */
    @Anonymous
    @PostMapping(value ="/verifySmsCode", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult verifySmsCode(@RequestBody SmsRequest smsRequest ) {
        String phoneNumber  = smsRequest.getPhoneNumber();
        String code = smsRequest.getCode();

        // 失败次数达到上限时给出明确提示，否则用户只会看到「验证码不正确」而不断重试
        if (verifyGuard.isLocked(VerifyGuard.SCENE_SMS, phoneNumber)) {
            return AjaxResult.error("验证码错误次数过多，请 " + VerifyGuard.LOCK_MINUTES + " 分钟后再试");
        }

        String key = "sms:verify:" + phoneNumber;
        String storedCode = redisTemplate.opsForValue().get(key);
        
        if (storedCode == null) {
            return AjaxResult.error("验证码已过期，请重新获取");
        }
        
        boolean verified = smsService.verifySmsCode(phoneNumber, code, storedCode);
        
        if (verified) {
            // 验证成功后删除验证码
            redisTemplate.delete(key);
            return AjaxResult.success("验证码验证成功");
        }

        if (verifyGuard.isLocked(VerifyGuard.SCENE_SMS, phoneNumber)) {
            return AjaxResult.error("验证码错误次数过多，请 " + VerifyGuard.LOCK_MINUTES + " 分钟后再试");
        }
        return AjaxResult.error("验证码不正确");
    }

    /**
     * 发送邮箱验证码
    */
    @Anonymous
    @PostMapping(value ="/sendEmailCode", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult sendEmailCode(@RequestBody EmailRequest emailRequest, HttpServletRequest request) {
        String email = emailRequest.getEmail();

        String rejected = verifyGuard.checkSend(VerifyGuard.SCENE_EMAIL, email, ClientIpUtils.resolve(request));
        if (rejected != null) {
            return AjaxResult.error(rejected);
        }

        // 生成验证码
        String verifyCode = emailService.generateVerifyCode();
        
        // 发送邮件
        boolean success = emailService.sendVerifyCode(email, verifyCode);
        
        if (success) {
            // 存储验证码到Redis，设置过期时间
            String key = "email:verify:" + email;
            redisTemplate.opsForValue().set(key, verifyCode, VERIFY_CODE_EXPIRE, TimeUnit.MINUTES);
            verifyGuard.markSent(VerifyGuard.SCENE_EMAIL, email);
            return AjaxResult.success("邮箱验证码发送成功");
        }
        
        return AjaxResult.error("邮箱验证码发送失败");
    }

    /**
     * 验证邮箱验证码
     */
    @Anonymous
    @PostMapping(value ="/verifyEmailCode", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult verifyEmailCode(@RequestBody EmailRequest emailRequest) {
        String email = emailRequest.getEmail();
        String code = emailRequest.getCode();

        if (verifyGuard.isLocked(VerifyGuard.SCENE_EMAIL, email)) {
            return AjaxResult.error("验证码错误次数过多，请 " + VerifyGuard.LOCK_MINUTES + " 分钟后再试");
        }

        String key = "email:verify:" + email;
        String storedCode = redisTemplate.opsForValue().get(key);
        
        if (storedCode == null) {
            return AjaxResult.error("验证码已过期，请重新获取");
        }
        
        boolean verified = emailService.verifyEmailCode(email, code, storedCode);
        
        if (verified) {
            // 验证成功后删除验证码
            redisTemplate.delete(key);
            return AjaxResult.success("验证码验证成功");
        }

        if (verifyGuard.isLocked(VerifyGuard.SCENE_EMAIL, email)) {
            return AjaxResult.error("验证码错误次数过多，请 " + VerifyGuard.LOCK_MINUTES + " 分钟后再试");
        }
        return AjaxResult.error("验证码不正确");
    }
}
