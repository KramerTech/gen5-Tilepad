# Lcom/android/systemui/consentscreen/D;->start()V as Tilepad patches it on a build whose stock body hashes to 68e6d95284ab8483
.method public start()V
    .registers 7

    const/4 v5, 0x1

    const/4 v4, 0x0

    new-instance v0, Landroid/os/Handler;

    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;

    move-result-object v1

    invoke-direct {v0, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    iput-object v0, p0, Lcom/android/systemui/consentscreen/D;->mHandler:Landroid/os/Handler;

    iget-object v0, p0, Lcom/android/systemui/l;->mContext:Landroid/content/Context;

    invoke-virtual {v0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;

    move-result-object v0

    invoke-virtual {v0}, Landroid/content/res/Resources;->getConfiguration()Landroid/content/res/Configuration;

    move-result-object v0

    iget-object v0, v0, Landroid/content/res/Configuration;->locale:Ljava/util/Locale;

    iput-object v0, p0, Lcom/android/systemui/consentscreen/D;->mLocale:Ljava/util/Locale;

    new-instance v0, Lcom/hkmc/userprofile/UserProfileManager;

    iget-object v1, p0, Lcom/android/systemui/l;->mContext:Landroid/content/Context;

    invoke-direct {v0, v1}, Lcom/hkmc/userprofile/UserProfileManager;-><init>(Landroid/content/Context;)V

    iput-object v0, p0, Lcom/android/systemui/consentscreen/D;->df:Lcom/hkmc/userprofile/UserProfileManager;

    const-string v0, "user_profile_driver"

    invoke-static {v0}, Landroid/provider/Settings$System;->getUriFor(Ljava/lang/String;)Landroid/net/Uri;

    iget-object v0, p0, Lcom/android/systemui/l;->mContext:Landroid/content/Context;

    invoke-virtual {v0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;

    move-result-object v0

    invoke-virtual {v0}, Landroid/content/res/Resources;->getConfiguration()Landroid/content/res/Configuration;

    move-result-object v0

    iget v0, v0, Landroid/content/res/Configuration;->uiMode:I

    and-int/lit8 v0, v0, 0x30

    iput v0, p0, Lcom/android/systemui/consentscreen/D;->ci:I

    invoke-static {}, Lcom/hkmc/Feature;->isSupportInfoBigData()Z

    move-result v0

    if-eqz v0, :cond_4e

    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->df()Z

    move-result v0

    if-eqz v0, :cond_4e

    invoke-static {}, Lcom/android/systemui/consentscreen/vcrm/a;->cQ()Lcom/android/systemui/consentscreen/vcrm/a;

    move-result-object v0

    iput-object v0, p0, Lcom/android/systemui/consentscreen/D;->nX:Lcom/android/systemui/consentscreen/vcrm/a;

    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->de()V

    :cond_4e
    new-instance v0, Landroid/content/IntentFilter;

    invoke-direct {v0}, Landroid/content/IntentFilter;-><init>()V

    sget-boolean v1, Lcom/mobis/platform/internal/BaseFeature;->FUNCTION_QUICKBOOT_ENABLE:Z

    if-ne v1, v5, :cond_c0

    const-string v1, "android.intent.action.RELOAD_SETTINGS"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    const-string v1, "android.intent.action.POST_NORMALBOOT"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    :cond_61
    :goto_61
    const-string v1, "com.mobis.user_profile.intent.action.SHOW_CONSENT"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    const-string v1, "FORCE_SHOW_CONSENTSCREEN"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    const-string v1, "com.broadcom.bt.hfdevice.profile.action.MOBIS_BT_CALL_STATUS"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    invoke-static {}, Lcom/android/systemui/consentscreen/D;->dd()Z

    move-result v1

    if-eqz v1, :cond_7b

    const-string v1, "com.hkmc.intent.action.ACTION_ACC_STATUS_CHANGED"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    :cond_7b
    invoke-static {}, Lcom/hkmc/Feature;->isSupportInfoBigData()Z

    move-result v1

    if-eqz v1, :cond_8c

    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->df()Z

    move-result v1

    if-eqz v1, :cond_8c

    const-string v1, "com.mobis.intent.action.SAVE_VCRM"

    invoke-virtual {v0, v1}, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V

    :cond_8c
    iget-object v1, p0, Lcom/android/systemui/l;->mContext:Landroid/content/Context;

    new-instance v2, Lcom/android/systemui/consentscreen/G;

    invoke-direct {v2, p0}, Lcom/android/systemui/consentscreen/G;-><init>(Lcom/android/systemui/consentscreen/D;)V

    invoke-virtual {v1, v2, v0}, Landroid/content/Context;->registerReceiver(Landroid/content/BroadcastReceiver;Landroid/content/IntentFilter;)Landroid/content/Intent;

    const-string v0, "sys.boot.show_screen"

    invoke-static {v0, v4}, Landroid/os/SystemProperties;->getBoolean(Ljava/lang/String;Z)Z

    move-result v0

    if-eqz v0, :cond_bf

    const-string v0, "sys.boot.confirm_screen"

    invoke-static {v0, v4}, Landroid/os/SystemProperties;->getBoolean(Ljava/lang/String;Z)Z

    move-result v0

    if-nez v0, :cond_bf

    const-string v0, "ConsentScreenUI"

    const-string v1, "SysmtemUI is restarted before consent screen is confirmed. So display consent screen again."

    invoke-static {v0, v1}, Landroid/util/Slog;->w(Ljava/lang/String;Ljava/lang/String;)I

    iput-boolean v5, p0, Lcom/android/systemui/consentscreen/D;->nP:Z

    sget-boolean v0, Lcom/mobis/platform/internal/BaseFeature;->FUNCTION_QUICKBOOT_ENABLE:Z

    if-ne v0, v5, :cond_bf

    iget-object v0, p0, Lcom/android/systemui/l;->mContext:Landroid/content/Context;

    new-instance v1, Landroid/content/Intent;

    const-string v2, "android.intent.action.RELOAD_SETTINGS"

    invoke-direct {v1, v2}, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

    invoke-virtual {v0, v1}, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

    :cond_bf
    return-void

    :cond_c0
    const-string v1, "sys.boot.show_screen"

    invoke-static {v1, v4}, Landroid/os/SystemProperties;->getBoolean(Ljava/lang/String;Z)Z

    move-result v1

    if-eqz v1, :cond_ed

    const-string v1, "sys.boot.confirm_screen"

    invoke-static {v1, v4}, Landroid/os/SystemProperties;->getBoolean(Ljava/lang/String;Z)Z

    move-result v1

    if-eqz v1, :cond_ed

    const-string v1, "ConsentScreenUI"

    const-string v2, "SystemUI is restarted, Consentscreen was already confirmed. So do not display Consentscreen again."

    invoke-static {v1, v2}, Landroid/util/Slog;->d(Ljava/lang/String;Ljava/lang/String;)I

    const v1, 0x8cff

    invoke-static {}, Landroid/os/SystemClock;->uptimeMillis()J

    move-result-wide v2

    invoke-static {v1, v2, v3}, Landroid/util/EventLog;->writeEvent(IJ)I

    move-result v1

    if-nez v1, :cond_61

    const-string v1, "ConsentScreenUI"

    const-string v2, "start() CONSENT_SCREEN_NO_CREATION_RESTARTED - writeEvent returned 0."

    invoke-static {v1, v2}, Landroid/util/Slog;->e(Ljava/lang/String;Ljava/lang/String;)I

    goto/16 :goto_61

    :cond_ed
    new-instance v1, Ljava/io/File;

    const-string v2, "/storage/upgrade/update.cfg"

    invoke-direct {v1, v2}, Ljava/io/File;-><init>(Ljava/lang/String;)V

    invoke-virtual {v1}, Ljava/io/File;->exists()Z

    move-result v1

    if-eqz v1, :cond_117

    const-string v1, "ConsentScreenUI"

    const-string v2, "update cfg file exists. Do not make new ConsentScreen"

    invoke-static {v1, v2}, Landroid/util/Slog;->d(Ljava/lang/String;Ljava/lang/String;)I

    const v1, 0x8cfd

    invoke-static {}, Landroid/os/SystemClock;->uptimeMillis()J

    move-result-wide v2

    invoke-static {v1, v2, v3}, Landroid/util/EventLog;->writeEvent(IJ)I

    move-result v1

    if-nez v1, :cond_61

    const-string v1, "ConsentScreenUI"

    const-string v2, "start() CONSENT_SCREEN_NO_CREATION_UPDATE - writeEvent returned 0."

    invoke-static {v1, v2}, Landroid/util/Slog;->e(Ljava/lang/String;Ljava/lang/String;)I

    goto/16 :goto_61

    :cond_117
    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->isFactoryMode()Z

    move-result v1

    if-eqz v1, :cond_13d

    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->dc()V

    const-string v1, "ConsentScreenUI"

    const-string v2, "FactoryMode is on. Do not make ConsentScreen"

    invoke-static {v1, v2}, Landroid/util/Slog;->d(Ljava/lang/String;Ljava/lang/String;)I

    const v1, 0x8cfe

    invoke-static {}, Landroid/os/SystemClock;->uptimeMillis()J

    move-result-wide v2

    invoke-static {v1, v2, v3}, Landroid/util/EventLog;->writeEvent(IJ)I

    move-result v1

    if-nez v1, :cond_61

    const-string v1, "ConsentScreenUI"

    const-string v2, "start() CONSENT_SCREEN_NO_CREATION_FACTORY - writeEvent returned 0."

    invoke-static {v1, v2}, Landroid/util/Slog;->e(Ljava/lang/String;Ljava/lang/String;)I

    goto/16 :goto_61

    :cond_13d
    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->db()Z

    move-result v1

    if-eqz v1, :cond_163

    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->dc()V

    const-string v1, "ConsentScreenUI"

    const-string v2, "WelcomeScreen should display. Do not make ConsentScreen"

    invoke-static {v1, v2}, Landroid/util/Slog;->d(Ljava/lang/String;Ljava/lang/String;)I

    const v1, 0x8d00

    invoke-static {}, Landroid/os/SystemClock;->uptimeMillis()J

    move-result-wide v2

    invoke-static {v1, v2, v3}, Landroid/util/EventLog;->writeEvent(IJ)I

    move-result v1

    if-nez v1, :cond_61

    const-string v1, "ConsentScreenUI"

    const-string v2, "start() CONSENT_SCREEN_NO_CREATION_WELCOME - writeEvent returned 0."

    invoke-static {v1, v2}, Landroid/util/Slog;->e(Ljava/lang/String;Ljava/lang/String;)I

    goto/16 :goto_61

    :cond_163
    invoke-direct {p0}, Lcom/android/systemui/consentscreen/D;->dc()V

    goto/16 :goto_61
.end method
