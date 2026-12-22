package com.offpolice.webradiobot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.offpolice.webradiobot.ui.theme.CardBg
import com.offpolice.webradiobot.ui.theme.DividerColor
import com.offpolice.webradiobot.ui.theme.PrimaryPink
import com.offpolice.webradiobot.ui.theme.SearchBg
import com.offpolice.webradiobot.ui.theme.SecondaryPink
import com.offpolice.webradiobot.ui.theme.TextMuted
import com.offpolice.webradiobot.ui.theme.TextPrimary
import com.offpolice.webradiobot.ui.theme.TextSecondary

enum class LegalDocumentType {
    PRIVACY_POLICY,
    TERMS_OF_USE
}

private data class LegalSection(
    val heading: String,
    val body: String
)

private data class LegalDocumentContent(
    val title: String,
    val updatedLabel: String,
    val sections: List<LegalSection>
)

private val LegalCardShape = RoundedCornerShape(16.dp)
private val LegalSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
fun SettingsLegalCard(
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTermsOfUse: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(LegalCardShape)
            .background(CardBg)
            .border(1.dp, TextPrimary.copy(alpha = 0.08f), LegalCardShape)
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = stringLoc("legal_heading").uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = PrimaryPink,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LegalMenuRow(
            icon = Icons.Outlined.PrivacyTip,
            title = stringLoc("privacy_policy"),
            testTag = "settings_privacy_policy_btn",
            onClick = onOpenPrivacyPolicy
        )

        HorizontalDivider(
            color = DividerColor,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        LegalMenuRow(
            icon = Icons.Outlined.Description,
            title = stringLoc("terms_of_use"),
            testTag = "settings_terms_of_use_btn",
            onClick = onOpenTermsOfUse
        )
    }
}

@Composable
private fun LegalMenuRow(
    icon: ImageVector,
    title: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(SearchBg.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = PrimaryPink,
                modifier = Modifier.size(19.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocumentSheet(
    type: LegalDocumentType,
    onDismiss: () -> Unit
) {
    val langSetting = LocalLanguageSetting.current
    val document = remember(type, langSetting) {
        getLegalDocument(type, Loc.resolve(langSetting))
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = LegalSheetShape,
        containerColor = CardBg,
        contentColor = TextPrimary,
        modifier = Modifier.testTag(
            if (type == LegalDocumentType.PRIVACY_POLICY) "privacy_policy_sheet" else "terms_of_use_sheet"
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PrimaryPink.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (type == LegalDocumentType.PRIVACY_POLICY) {
                            Icons.Outlined.PrivacyTip
                        } else {
                            Icons.Outlined.Description
                        },
                        contentDescription = document.title,
                        tint = PrimaryPink,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = document.updatedLabel,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("legal_sheet_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringLoc("legal_close"),
                        tint = TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                document.sections.forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = section.heading,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = section.body,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SecondaryPink,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("legal_sheet_ok_btn")
            ) {
                Text(
                    text = stringLoc("legal_close"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun LegalConsentDialog(
    onAccept: () -> Unit
) {
    var acceptedChecked by remember { mutableStateOf(false) }
    var previewDoc by remember { mutableStateOf<LegalDocumentType?>(null) }

    Dialog(
        onDismissRequest = { /* Mandatory acceptance on first launch */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                .padding(22.dp)
                .testTag("legal_consent_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(PrimaryPink.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PrivacyTip,
                    contentDescription = null,
                    tint = PrimaryPink,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringLoc("legal_consent_title"),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringLoc("legal_consent_body"),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LegalCardShape)
                    .background(SearchBg.copy(alpha = 0.45f))
            ) {
                LegalMenuRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = stringLoc("privacy_policy"),
                    testTag = "legal_consent_open_privacy",
                    onClick = { previewDoc = LegalDocumentType.PRIVACY_POLICY }
                )

                HorizontalDivider(
                    color = DividerColor,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                LegalMenuRow(
                    icon = Icons.Outlined.Description,
                    title = stringLoc("terms_of_use"),
                    testTag = "legal_consent_open_terms",
                    onClick = { previewDoc = LegalDocumentType.TERMS_OF_USE }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { acceptedChecked = !acceptedChecked }
                    .padding(end = 6.dp, top = 4.dp, bottom = 4.dp)
                    .testTag("legal_consent_checkbox_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = acceptedChecked,
                    onCheckedChange = { acceptedChecked = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = PrimaryPink,
                        uncheckedColor = TextMuted,
                        checkmarkColor = Color.White
                    ),
                    modifier = Modifier.testTag("legal_consent_checkbox")
                )
                Text(
                    text = stringLoc("legal_consent_checkbox"),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onAccept,
                enabled = acceptedChecked,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryPink,
                    contentColor = Color.White,
                    disabledContainerColor = SearchBg,
                    disabledContentColor = TextMuted
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("legal_consent_accept_btn")
            ) {
                Text(
                    text = stringLoc("legal_consent_accept"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    previewDoc?.let { docType ->
        LegalDocumentSheet(
            type = docType,
            onDismiss = { previewDoc = null }
        )
    }
}

private fun getLegalDocument(
    type: LegalDocumentType,
    lang: AppLanguageSetting
): LegalDocumentContent {
    return when (type) {
        LegalDocumentType.PRIVACY_POLICY -> privacyPolicyFor(lang)
        LegalDocumentType.TERMS_OF_USE -> termsOfUseFor(lang)
    }
}

private fun privacyPolicyFor(lang: AppLanguageSetting): LegalDocumentContent = when (lang) {
    AppLanguageSetting.RU -> LegalDocumentContent(
        title = "Политика конфиденциальности",
        updatedLabel = "WebRadioBot • Обновлено: декабрь 2026",
        sections = listOf(
            LegalSection(
                "1. Общие положения",
                "WebRadioBot не требует регистрации, не собирает личные данные пользователей на собственных серверах и не использует сторонние SDK аналитики или отслеживания."
            ),
            LegalSection(
                "2. Локальное хранение данных",
                "Избранные станции, кэш каталога, последняя выбранная станция, тема, язык и настройки 12-полосного эквалайзера хранятся исключительно на вашем устройстве и не передаются разработчику."
            ),
            LegalSection(
                "3. Сетевые подключения",
                "Для загрузки списка станций приложение обращается к публичному каталогу Radio Browser (radio-browser.info). Воспроизведение аудио идёт напрямую с серверов выбранных радиостанций, которые могут видеть стандартные сетевые данные (например, IP-адрес и заголовок User-Agent)."
            ),
            LegalSection(
                "4. Разрешения и обработка аудио",
                "Визуализация ритма и эквалайзер работают локально с аудиопотоком внутри приложения без доступа к микрофону. Разрешения используются только для воспроизведения в фоне, показа уведомления плеера, доступа к интернету и установки обновлений по вашему запросу."
            ),
            LegalSection(
                "5. Внешние переходы",
                "При нажатии на поиск трека в Google, YouTube или YouTube Music либо на внешние ссылки открываются сторонние сервисы, на которые распространяются их собственные политики конфиденциальности."
            ),
            LegalSection(
                "6. Изменения и связь",
                "Политика может обновляться вместе с новыми версиями приложения. По вопросам конфиденциальности вы можете обратиться к нам через Настройки / Полезные ссылки."
            )
        )
    )
    AppLanguageSetting.UK -> LegalDocumentContent(
        title = "Політика конфіденційності",
        updatedLabel = "WebRadioBot • Оновлено: грудень 2026",
        sections = listOf(
            LegalSection(
                "1. Загальні положення",
                "WebRadioBot не вимагає реєстрації, не збирає особисті дані на власних серверах та не використовує сторонні SDK аналітики чи відстеження."
            ),
            LegalSection(
                "2. Локальне зберігання",
                "Улюблені станції, кеш каталогу, остання вибрана станція, тема, мова та налаштування 12-смугового еквалайзера зберігаються виключно на вашому пристрої."
            ),
            LegalSection(
                "3. Мережеві з'єднання",
                "Каталог станцій завантажується через публічний сервіс Radio Browser (radio-browser.info). Аудіо відтворюється напряму з серверів обраних радіостанцій, які можуть отримувати стандартні технічні дані (IP-адресу, User-Agent)."
            ),
            LegalSection(
                "4. Дозволи та аудіо",
                "Візуалізація ритму та еквалайзер обробляють звук локально всередині застосунку без доступу до мікрофона. Дозволи використовуються лише для фонового відтворення, сповіщень плеєра, інтернету та встановлення оновлень за вашим запитом."
            ),
            LegalSection(
                "5. Зовнішні сервіси",
                "Перехід до пошуку в Google, YouTube, YouTube Music або за зовнішніми посиланнями відкриває сторонні сервіси з їхніми власними правилами конфіденційності."
            ),
            LegalSection(
                "6. Оновлення та контакти",
                "Політика може оновлюватися разом із застосунком. З питань конфіденційності ви можете звернутися до нас через Налаштування / Корисні посилання."
            )
        )
    )
    AppLanguageSetting.JA -> LegalDocumentContent(
        title = "プライバシーポリシー",
        updatedLabel = "WebRadioBot • 更新日: 2026年12月",
        sections = listOf(
            LegalSection(
                "1. 個人情報の収集について",
                "WebRadioBotはアカウント登録を必要とせず、開発者のサーバーに個人データを収集しません。トラッキングSDKも一切含まれていません。"
            ),
            LegalSection(
                "2. 端末内データ保存",
                "お気に入り局、キャッシュされた局一覧、最後に再生した局、テーマ、言語、12バンドイコライザーの設定はお使いの端末内にのみ保存されます。"
            ),
            LegalSection(
                "3. ネットワーク通信",
                "放送局一覧の取得に公開ディレクトリRadio Browser (radio-browser.info)を利用します。音声は各放送局のサーバーから直接配信されるため、放送局側がIPアドレスやUser-Agentを受け取る場合があります。"
            ),
            LegalSection(
                "4. 権限と音声処理",
                "リズム可視化とイコライザーはマイク権限を使わずアプリ内でローカル処理されます。必要な権限はインターネット接続、バックグラウンド再生、再生通知、手動更新のインストールのみです。"
            ),
            LegalSection(
                "5. 外部サービス",
                "Google・YouTube・YouTube Musicでの曲名検索や外部リンクは、各サービスのプライバシーポリシーが適用されます。"
            ),
            LegalSection(
                "6. 変更とお問い合わせ",
                "本ポリシーはアプリの更新に伴い変更される場合があります。プライバシーに関するお問い合わせは「設定 / 便利なリンク」からご連絡いただけます。"
            )
        )
    )
    AppLanguageSetting.KO -> LegalDocumentContent(
        title = "개인정보 처리방침",
        updatedLabel = "WebRadioBot • 업데이트: 2026년 12월",
        sections = listOf(
            LegalSection(
                "1. 개인정보 미수집",
                "WebRadioBot은 회원가입이 필요 없으며 개발자 서버로 개인 데이터를 수집하지 않습니다. 분석/추적 SDK를 포함하지 않습니다."
            ),
            LegalSection(
                "2. 기기 내 저장",
                "즐겨찾기 방송국, 캐시된 목록, 마지막 재생 방송국, 테마, 언어 및 12밴드 이퀄라이저 설정은 사용자의 기기에만 저장됩니다."
            ),
            LegalSection(
                "3. 네트워크 연결",
                "방송국 목록은 공개 디렉터리 Radio Browser (radio-browser.info)에서 가져옵니다. 오디오는 각 방송국 서버에서 직접 스트리밍되며 해당 서버가 IP 주소와 User-Agent를 수신할 수 있습니다."
            ),
            LegalSection(
                "4. 권한 및 오디오 처리",
                "리듬 시각화 및 이퀄라이저는 마이크 권한 없이 앱 내부에서 로컬로 처리됩니다. 권한은 인터넷, 백그라운드 재생, 알림 표시 및 사용자 요청에 따른 업데이트 설치에만 사용됩니다."
            ),
            LegalSection(
                "5. 외부 링크",
                "Google, YouTube, YouTube Music 검색 및 외부 링크 이용 시 각 서비스의 개인정보 처리방침이 적용됩니다."
            ),
            LegalSection(
                "6. 변경 및 문의",
                "본 방침은 앱 업데이트에 따라 변경될 수 있습니다. 개인정보 관련 문의는 '설정 / 유용한 링크'를 통해 연락해 주실 수 있습니다."
            )
        )
    )
    AppLanguageSetting.ZH_CN -> LegalDocumentContent(
        title = "隐私政策",
        updatedLabel = "WebRadioBot • 更新于：2026年12月",
        sections = listOf(
            LegalSection(
                "1. 数据收集",
                "WebRadioBot 无需注册账号，不会在开发者服务器上收集您的个人数据，也不使用第三方统计或追踪 SDK。"
            ),
            LegalSection(
                "2. 本地存储",
                "收藏电台、电台列表缓存、上次播放记录、主题、语言及12段均衡器设置仅保存在您的设备本地。"
            ),
            LegalSection(
                "3. 网络连接",
                "电台目录通过公开服务 Radio Browser (radio-browser.info) 获取。音频流直接来自各电台服务器，对方服务器可能会收到标准的 IP 地址与 User-Agent。"
            ),
            LegalSection(
                "4. 权限与音频处理",
                "音乐节奏可视化与均衡器均在应用内本地处理，不需要麦克风权限。权限仅用于联网、后台播放、媒体通知以及按您操作安装更新。"
            ),
            LegalSection(
                "5. 外部服务",
                "点击在 Google、YouTube 或 YouTube Music 中搜索或打开外部链接时，将跳转至对应第三方服务并适用其隐私政策。"
            ),
            LegalSection(
                "6. 变更与联系",
                "本政策可能会随应用版本更新而调整。如有隐私相关问题，您可以通过“设置 / 实用链接”联系我们。"
            )
        )
    )
    AppLanguageSetting.ZH_TW -> LegalDocumentContent(
        title = "隱私權政策",
        updatedLabel = "WebRadioBot • 更新於：2026年12月",
        sections = listOf(
            LegalSection(
                "1. 資料收集",
                "WebRadioBot 無需註冊帳號，不會在開發者伺服器上收集您的個人資料，亦不使用第三方分析或追蹤 SDK。"
            ),
            LegalSection(
                "2. 本機儲存",
                "最愛電台、電台清單快取、上次播放紀錄、主題、語言及12段等化器設定僅儲存在您的裝置本機。"
            ),
            LegalSection(
                "3. 網路連線",
                "電台目錄透過公開服務 Radio Browser (radio-browser.info) 取得。音訊串流直接來自各電台伺服器，對方伺服器可能會收到標準的 IP 位址與 User-Agent。"
            ),
            LegalSection(
                "4. 權限與音訊處理",
                "音樂節奏視覺化與等化器皆在應用程式內本機處理，無需麥克風權限。權限僅用於連線、背景播放、媒體通知及依您操作安裝更新。"
            ),
            LegalSection(
                "5. 外部服務",
                "點擊在 Google、YouTube 或 YouTube Music 中搜尋或開啟外部連結時，將前往對應第三方服務並適用其隱私權政策。"
            ),
            LegalSection(
                "6. 變更與聯絡",
                "本政策可能會隨應用程式版本更新而調整。如有隱私相關問題，您可以透過「設定 / 實用連結」聯絡我們。"
            )
        )
    )
    else -> LegalDocumentContent(
        title = "Privacy Policy",
        updatedLabel = "WebRadioBot • Updated: December 2026",
        sections = listOf(
            LegalSection(
                "1. Overview",
                "WebRadioBot does not require an account, does not collect personal information on developer servers, and uses no third-party analytics or tracking SDKs."
            ),
            LegalSection(
                "2. Local Storage",
                "Favorite stations, cached station listings, last played station metadata, theme, language, and 12-band equalizer settings are stored strictly on your device."
            ),
            LegalSection(
                "3. Network Connections",
                "Station listings are fetched from the public Radio Browser directory (radio-browser.info). Audio streams connect directly to third-party radio servers, which may receive standard connection details such as IP address and User-Agent."
            ),
            LegalSection(
                "4. Permissions & Audio Processing",
                "The real-time rhythm visualizer and equalizer process audio locally inside the app without microphone access. Permissions are used solely for internet streaming, background playback, media notifications, and user-initiated update installation."
            ),
            LegalSection(
                "5. External Services",
                "Searching track names on Google, YouTube, or YouTube Music or opening external links launches third-party services governed by their own privacy policies."
            ),
            LegalSection(
                "6. Updates & Contact",
                "This policy may be updated with new releases. For privacy inquiries, you can contact us via Settings / Useful Links."
            )
        )
    )
}

private fun termsOfUseFor(lang: AppLanguageSetting): LegalDocumentContent = when (lang) {
    AppLanguageSetting.RU -> LegalDocumentContent(
        title = "Условия использования",
        updatedLabel = "WebRadioBot • Обновлено: декабрь 2026",
        sections = listOf(
            LegalSection(
                "1. Принятие условий",
                "Используя приложение WebRadioBot, вы соглашаетесь с настоящими условиями использования."
            ),
            LegalSection(
                "2. Назначение сервиса",
                "WebRadioBot — это плеер для прослушивания общедоступных интернет-радиостанций из каталога Radio Browser. Приложение не размещает и не транслирует собственный аудиоконтент."
            ),
            LegalSection(
                "3. Сторонние потоки и права",
                "Доступность, качество, содержание эфира и метаданные треков полностью зависят от соответствующих радиостанций. Все права на аудиоматериалы, названия и логотипы принадлежат их правообладателям."
            ),
            LegalSection(
                "4. Интернет-трафик",
                "Прослушивание онлайн-радио расходует интернет-трафик. Ответственность за расходы по тарифному плану мобильной связи или интернета несёт пользователь."
            ),
            LegalSection(
                "5. Отказ от гарантий",
                "Приложение предоставляется «как есть». Разработчик не гарантирует бесперебойную работу сторонних потоков или серверов каталога и не несёт ответственности за временную недоступность отдельных станций."
            ),
            LegalSection(
                "6. Обновление условий",
                "Условия использования могут периодически обновляться вместе с новыми версиями приложения. Продолжая использование после обновления, вы принимаете актуальную редакцию."
            )
        )
    )
    AppLanguageSetting.UK -> LegalDocumentContent(
        title = "Умови використання",
        updatedLabel = "WebRadioBot • Оновлено: грудень 2026",
        sections = listOf(
            LegalSection(
                "1. Прийняття умов",
                "Користуючись застосунком WebRadioBot, ви погоджуєтеся з цими умовами використання."
            ),
            LegalSection(
                "2. Призначення сервісу",
                "WebRadioBot — це плеєр для прослуховування загальнодоступних інтернет-радіостанцій із каталогу Radio Browser. Застосунок не розміщує та не транслює власний аудіоконтент."
            ),
            LegalSection(
                "3. Сторонні потоки та права",
                "Доступність, якість, зміст ефіру та метадані треків залежать від відповідних радіостанцій. Усі права на аудіоматеріали, назви й логотипи належать їхнім правовласникам."
            ),
            LegalSection(
                "4. Інтернет-трафік",
                "Прослуховування онлайн-радіо споживає інтернет-трафік. Витрати за тарифами мобільного зв'язку чи інтернету несе користувач."
            ),
            LegalSection(
                "5. Відмова від гарантій",
                "Застосунок надається «як є». Розробник не гарантує безперервну роботу сторонніх потоків або серверів каталогу та не відповідає за тимчасову недоступність окремих станцій."
            ),
            LegalSection(
                "6. Зміна умов",
                "Умови можуть оновлюватися разом із новими версіями застосунку. Подальше використання означає згоду з оновленою редакцією."
            )
        )
    )
    AppLanguageSetting.JA -> LegalDocumentContent(
        title = "利用規約",
        updatedLabel = "WebRadioBot • 更新日: 2026年12月",
        sections = listOf(
            LegalSection(
                "1. 規約への同意",
                "WebRadioBotをご利用いただくことで、本利用規約に同意したものとみなされます。"
            ),
            LegalSection(
                "2. サービス内容",
                "WebRadioBotはRadio Browserの公開ディレクトリに掲載されたインターネットラジオを再生するプレーヤーです。独自の音声コンテンツの配信・保管は行いません。"
            ),
            LegalSection(
                "3. 第三者配信と権利",
                "各放送局の配信状況、音質、放送内容、楽曲メタデータは各放送局が管理します。音声、名称、ロゴの権利は各権利者に帰属します。"
            ),
            LegalSection(
                "4. 通信料金",
                "ストリーミング再生にはデータ通信が発生します。通信料金はユーザーのご負担となります。"
            ),
            LegalSection(
                "5. 免責事項",
                "本アプリは現状有姿で提供されます。第三者サーバーや配信の継続性・可用性について開発者は保証いたしません。"
            )
        )
    )
    AppLanguageSetting.KO -> LegalDocumentContent(
        title = "이용약관",
        updatedLabel = "WebRadioBot • 업데이트: 2026년 12월",
        sections = listOf(
            LegalSection(
                "1. 약관 동의",
                "WebRadioBot을 이용함으로써 본 이용약관에 동의하는 것으로 간주됩니다."
            ),
            LegalSection(
                "2. 서비스 성격",
                "WebRadioBot은 Radio Browser 공개 디렉터리의 인터넷 라디오 방송국을 재생하는 플레이어이며 자체 오디오 콘텐츠를 호스팅하지 않습니다."
            ),
            LegalSection(
                "3. 제3자 스트림 및 권리",
                "방송 가용성, 음질, 방송 내용 및 트랙 정보는 각 방송국의 책임입니다. 모든 오디오, 이름 및 로고의 권리는 원저작권자에게 귀속됩니다."
            ),
            LegalSection(
                "4. 데이터 사용",
                "온라인 라디오 스트리밍 시 데이터 통신이 발생하며 관련 요금은 사용자 부담입니다."
            ),
            LegalSection(
                "5. 면책 조항",
                "본 앱은 있는 그대로 제공됩니다. 개발자는 외부 스트림이나 디렉터리 서버의 중단 없는 작동을 보장하지 않습니다."
            )
        )
    )
    AppLanguageSetting.ZH_CN -> LegalDocumentContent(
        title = "使用条款",
        updatedLabel = "WebRadioBot • 更新于：2026年12月",
        sections = listOf(
            LegalSection(
                "1. 条款接受",
                "使用 WebRadioBot 即表示您同意本使用条款。"
            ),
            LegalSection(
                "2. 服务说明",
                "WebRadioBot 是一款用于播放 Radio Browser 公开目录中网络电台的播放器，不托管或自有任何音频内容。"
            ),
            LegalSection(
                "3. 第三方内容与版权",
                "各电台的可用性、音质、播放内容和曲目信息均由相应电台提供。音频、名称及徽标的所有权利归各自权利人所有。"
            ),
            LegalSection(
                "4. 网络流量",
                "在线收听广播会消耗网络流量，相关通信费用由用户自行承担。"
            ),
            LegalSection(
                "5. 免责声明",
                "本应用按“原样”提供，开发者不保证第三方音频流或目录服务器持续可用。"
            )
        )
    )
    AppLanguageSetting.ZH_TW -> LegalDocumentContent(
        title = "使用條款",
        updatedLabel = "WebRadioBot • 更新於：2026年12月",
        sections = listOf(
            LegalSection(
                "1. 條款接受",
                "使用 WebRadioBot 即表示您同意本使用條款。"
            ),
            LegalSection(
                "2. 服務說明",
                "WebRadioBot 是一款用於播放 Radio Browser 公開目錄中網路電台的播放器，不代管或自有任何音訊內容。"
            ),
            LegalSection(
                "3. 第三方內容與版權",
                "各電台的可用性、音質、播放內容及曲目資訊均由相應電台提供。音訊、名稱及標誌的所有權利歸各自權利人所有。"
            ),
            LegalSection(
                "4. 網路流量",
                "線上收聽廣播會消耗網路流量，相關通訊費用由使用者自行負擔。"
            ),
            LegalSection(
                "5. 免責聲明",
                "本應用程式依「現狀」提供，開發者不保證第三方音訊串流或目錄伺服器持續可用。"
            )
        )
    )
    else -> LegalDocumentContent(
        title = "Terms of Use",
        updatedLabel = "WebRadioBot • Updated: December 2026",
        sections = listOf(
            LegalSection(
                "1. Acceptance",
                "By using WebRadioBot, you agree to these Terms of Use."
            ),
            LegalSection(
                "2. Service Purpose",
                "WebRadioBot is a player for listening to publicly available internet radio stations listed in the Radio Browser directory. The app does not host or broadcast its own audio content."
            ),
            LegalSection(
                "3. Third-Party Streams & Rights",
                "Station availability, audio quality, broadcast content, and track metadata are managed by the respective radio stations. All rights to audio streams, names, and logos belong to their rightful owners."
            ),
            LegalSection(
                "4. Data Usage",
                "Streaming internet radio consumes network data. Any mobile or internet data charges are your responsibility."
            ),
            LegalSection(
                "5. Disclaimer",
                "The app is provided \"as is\" without warranties. The developer does not guarantee uninterrupted availability of third-party streams or directory servers."
            ),
            LegalSection(
                "6. Changes to Terms",
                "These terms may be updated with future versions of the app. Continued use constitutes acceptance of the updated terms."
            )
        )
    )
}
