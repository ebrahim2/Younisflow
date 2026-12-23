package com.younis.flow;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.telephony.SmsMessage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

public class SmsReceiver extends BroadcastReceiver {
    public static final String ACTION_BANK_SMS = "com.younis.flow.BANK_SMS_RECEIVED";
    public static final String PREFS_NAME = "younis_flow_native_prefs";
    public static final String KEY_PENDING_SMS = "pending_sms_json";

    public static boolean isBankSms(String sender, String body) {
        if (body == null) return false;
        String text = (sender + " " + body).toLowerCase(Locale.ROOT);
        String[] keywords = {
            "sar", "egp", "usd", "aed", "kwd", "ر.س", "ج.م", "ريال", "جنيه",
            "شراء", "مدى", "mada", "pos", "خصم", "حوالة", "حواله", "تحويل",
            "سحب", "إيداع", "ايداع", "سداد", "فاتورة", "فاتوره", "استرداد",
            "purchase", "debit", "credit", "transfer", "payment", "refund",
            "instapay", "انستا باي", "فودافون كاش", "vodafone", "enjaz", "إنجاز",
            "alrajhi", "الراجحي", "alinma", "الإنماء", "snb", "الأهلي", "cib",
            "tamara", "تمارا", "tabby", "تابي", "valu", "stcpay", "urpay", "barq"
        };
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) {
            return;
        }
        Bundle bundle = intent.getExtras();
        if (bundle == null) return;

        Object[] pdus = (Object[]) bundle.get("pdus");
        String format = bundle.getString("format");
        if (pdus == null || pdus.length == 0) return;

        StringBuilder fullBody = new StringBuilder();
        String sender = "";
        long timestamp = System.currentTimeMillis();

        for (Object pdu : pdus) {
            SmsMessage msg = (format != null)
                ? SmsMessage.createFromPdu((byte[]) pdu, format)
                : SmsMessage.createFromPdu((byte[]) pdu);
            if (msg != null) {
                if (sender.isEmpty() && msg.getDisplayOriginatingAddress() != null) {
                    sender = msg.getDisplayOriginatingAddress();
                }
                if (msg.getMessageBody() != null) {
                    fullBody.append(msg.getMessageBody());
                }
                timestamp = msg.getTimestampMillis();
            }
        }

        String body = fullBody.toString().trim();
        if (!isBankSms(sender, body)) return;

        try {
            JSONObject obj = new JSONObject();
            obj.put("sender", sender);
            obj.put("body", body);
            obj.put("date", timestamp);

            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String existing = prefs.getString(KEY_PENDING_SMS, "[]");
            JSONArray arr = new JSONArray(existing);
            arr.put(obj);
            if (arr.length() > 50) {
                JSONArray trimmed = new JSONArray();
                for (int i = arr.length() - 50; i < arr.length(); i++) {
                    trimmed.put(arr.get(i));
                }
                arr = trimmed;
            }
            prefs.edit().putString(KEY_PENDING_SMS, arr.toString()).apply();

            Intent localIntent = new Intent(ACTION_BANK_SMS);
            localIntent.setPackage(context.getPackageName());
            localIntent.putExtra("sms_json", obj.toString());
            context.sendBroadcast(localIntent);
        } catch (Exception ignored) {
        }
    }
}
