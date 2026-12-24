package com.focusgarden.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import static com.focusgarden.app.GardenUi.*;

final class UsagePolicyUi {
    static final String NOTICE_TITLE = "使用须知与免责声明";
    static final String PRIVACY_TITLE = "松时隐私政策";
    static final String[] NOTICE = {
            "松时用于个人时间管理与习惯记录。自律倒计时、目的模式、早睡锁机和规则锁定会根据所选设置限制应用访问或设置修改。开启前，请核对限制范围、结束时间和退出条件。",
            "如果你正在值班、出行、就医，或需要随时接听电话、查看消息，请先确认锁机期间能打开系统电话和必要应用。无法确认时，请暂缓开启。",
            "Android 系统版本、设备厂商的后台管理、权限变更和定位环境，都可能影响拦截、计时、计步与打卡。应用中的统计与打卡记录仅供个人参考。更换设备、卸载应用或清除数据前，请先确认所需备份已成功保存。",
            "松时官方版本免费提供，项目源码公开。请通过项目的 Gitee 或 GitHub 发布页获取官方安装包。第三方素材的权利归各自权利人，使用和分发应遵循相应授权。",
            "如遇误拦截、数据异常或版权问题，可通过「设置 → 反馈与交流」联系开发者。相关责任依照适用法律承担。"
    };
    static final String LOCATION_TITLE = "允许区域打卡使用精确位置？";
    static final String LOCATION_NOTICE = """
            松时仅在你主动设置打卡点或点击「到达打卡」时使用精确位置，以判断你是否在设定范围内。本次打卡的定位坐标仅用于当次判断。你主动保存的打卡点坐标会留在本机，开启备份后也可能写入备份文件。

            精确位置可能反映你的常去地点。你可以拒绝或在系统设置中撤回授权。未授权时，无法获取打卡点位置或完成到达打卡，其他功能仍可使用。点击「不同意，返回」将结束本次定位操作并返回上一页。
            """.trim();

    private UsagePolicyUi() {}

    static TextView privacyButton(Activity activity) {
        TextView button = secondaryButton(activity, "查看隐私政策");
        button.setOnClickListener(v -> {
            tapHaptic(v);
            showPrivacy(activity);
        });
        return button;
    }

    static LinearLayout noticeBody(Activity activity) {
        LinearLayout body = column(activity);
        for (int i = 0; i < NOTICE.length; i++) {
            if (i > 0) gap(body, 9);
            TextView paragraph = text(activity, NOTICE[i], 14, i == 1 ? INK : INK_SUB, i == 1);
            paragraph.setLineSpacing(dp(activity, 3), 1.08f);
            body.addView(paragraph, -1, -2);
        }
        gap(body, 12);
        body.addView(privacyButton(activity), -1, -2);
        return body;
    }

    static void showNotice(Activity activity) {
        cardDialog(activity, R.drawable.ic_info, BLUE_SOFT, BLUE, NOTICE_TITLE, null, noticeBody(activity),
                null, "关闭", false, true, null);
    }

    static void showPrivacy(Activity activity) {
        LinearLayout body = column(activity);
        section(activity, body, "适用范围与联系方式", String.format(java.util.Locale.ROOT, """
                适用于松时 Android 官方版。
                生效日期　2026 年 12 月 5 日
                个人信息处理者　简松子（Jiansz）
                联系邮箱　%s

                松时无需注册账号。自律、应用管控、挑战和打卡数据在设备上处理。联网更新会向发布平台发出请求。开启自动备份后，松时会将备份写入你选择的目录。
                """, FocusSheets.AUTHOR_EMAIL));
        section(activity, body, "我们使用哪些信息", """
                应用选择与管控。读取可启动应用的名称、图标和包名，供你选择受限应用、学习应用和白名单。启用无障碍服务后，松时使用包名、窗口变化及窗口状态识别前台应用并执行拦截，不读取聊天文字、密码或输入内容，不录制屏幕。

                息屏奖励。开启后，松时通过已连接的守护服务在本机判断息屏、亮屏和解锁时间，记录有效时长、最近一段起止时间和奖励进度，用于兑换及趋势统计。这些记录可能写入备份，可在兑换页关闭息屏奖励。

                使用时长统计。获得使用情况访问权限后，从 Android 提供的应用使用事件中计算已配置应用的前台时长，用于统计校准和时长扣减。

                计时、待办与挑战。保存你填写的待办、戒断项目、复发记录和作息设置，以及产生的计时、签到、奖励和兑换记录，用于执行规则、显示进度和回顾历史。

                计步与早起扫码。使用系统计步传感器记录步数，用于步数兑换和早起步行任务。开启后台守护时，计步可能在后台运行。早起扫码时，相机画面仅在本机用于识别二维码。绑定时保存二维码的校验摘要，不保存或上传原始内容和相机画面。

                自定义图片。通过系统文件选择器读取你主动选择的图片，将所选图片保存在应用目录，用作拦截界面、计时背景或壁纸。

                通知、守护与更新安装。通知用于提醒和显示前台服务状态。悬浮窗用于显示悬浮小球等界面。电池优化豁免用于帮助服务持续运行，设备管理器用于防冲动卸载。安装权限用于在你确认后安装松时更新。
                """);
        section(activity, body, "区域打卡与精确位置", """
                只有在你主动获取或更新打卡点位置、或点击「到达打卡」时，松时才调用 Android 系统定位，短时读取经纬度和定位精度，用于设置点位或判断你是否在打卡半径内。松时不在后台持续获取位置，也不记录移动轨迹。

                保存打卡点时，松时在本机保存点位名称、经纬度、定位精度和打卡半径。到达打卡时，本次定位坐标仅用于当次判断，成功后保存点位标识、名称和打卡时间。你可以撤回位置权限或删除打卡点。删除点位后，已有打卡历史仍可查看。开启备份时，点位和打卡记录可能写入备份文件。
                """);
        section(activity, body, "联网更新、外部链接与反馈", """
                松时启动时会在后台检查更新，你也可以手动检查。应用优先访问 Gitee，失败时回退到 GitHub。检查更新或下载安装包时，发布平台可能处理 IP 地址、请求时间和客户端标识等连接信息。更新请求不包含打卡坐标、应用使用时长或挑战记录。

                你主动打开外部网页后，相关服务按其隐私政策处理访问数据。通过邮件反馈时，我们使用你的发件地址、邮件内容及主动附上的文件处理和回复反馈。反馈处理完毕后，相关邮件及附件会在 30 天内删除。
                """);
        addLink(activity, body, "Gitee 隐私政策", "https://gitee.com/terms/privacy_terms");
        addLink(activity, body, "GitHub 隐私声明",
                "https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement");
        section(activity, body, "保存、备份与删除", """
                使用记录和设置保存在应用私有存储中。保存数据时，松时会清理超过 90 天的收支时间线明细。自律累计统计、打卡历史等其他记录可在本机长期保留，直至删除对应数据或清除应用数据。

                开启自动备份后，松时会在所选目录中保留最近 3 份自动备份。备份文件未加密，可能包含打卡点坐标、习惯记录和自定义图片。如果选择由网盘提供的目录，文件可能由该网盘服务同步。关闭备份、清除应用数据或卸载松时后，已写到所选目录的备份需另行删除。

                你可以在 Android 系统设置中管理授权。拒绝或撤回权限会影响依赖该权限的功能，已有记录需另行删除。你可以在松时内查看统计并管理支持编辑或删除的项目，也可通过 Android 的「应用信息 → 存储」清除本机松时数据。你还可以通过本政策所列邮箱，依法提出查阅、复制、更正、删除个人信息或解释本政策的请求。
                """);
        section(activity, body, "未成年人保护与政策更新", """
                未满十四周岁的用户请与监护人共同阅读本政策。处理未满十四周岁用户的个人信息前，须依法取得监护人同意。监护人可通过联系邮箱提出请求。

                个人信息的处理目的、方式或种类发生变化时，我们会告知变更内容，并在依法需要时重新征求同意。
                """);
        cardDialog(activity, R.drawable.ic_shield, BLUE_SOFT, BLUE, PRIVACY_TITLE, null, body,
                null, "关闭", false, true, null);
    }

    private static void section(Activity activity, LinearLayout parent, String title, String content) {
        if (parent.getChildCount() > 0) gap(parent, 16);
        parent.addView(text(activity, title, 15, INK, true), -1, -2);
        gap(parent, 6);
        TextView paragraph = text(activity, content.trim(), 14, INK_SUB, false);
        paragraph.setLineSpacing(dp(activity, 3), 1.08f);
        parent.addView(paragraph, -1, -2);
    }

    private static void addLink(Activity activity, LinearLayout parent, String label, String url) {
        gap(parent, 6);
        TextView button = secondaryButton(activity, label);
        button.setOnClickListener(v -> {
            tapHaptic(v);
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (ActivityNotFoundException ignored) {
                Toast.makeText(activity, "未找到可打开链接的浏览器", Toast.LENGTH_SHORT).show();
            }
        });
        parent.addView(button, -1, -2);
    }
}
