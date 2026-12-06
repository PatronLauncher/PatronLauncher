; PatronLauncher NSIS kancaları.
; Kaldırırken (güncelleme ya da sessiz kaldırma değilse) launcher'ın geri bildirim penceresi açılır ve beklenir.
; Pencere "bütün verilerimi sil" seçilerek kapanırsa çıkış kodu 10 olur; Tauri'nin uygulama verisi (WebView önbelleği)
; de silinir. Pencere açılamazsa kaldırma her zamanki gibi sürer.
!macro NSIS_HOOK_PREUNINSTALL
  ${If} $UpdateMode <> 1
  ${AndIfNot} ${Silent}
    ${If} ${FileExists} "$INSTDIR\${MAINBINARYNAME}.exe"
      ; Açık launcher/oyun dosyaları tutarken veri silinmesin: önce kapatılması istenir.
      !insertmacro CheckIfAppIsRunning "$INSTDIR\${MAINBINARYNAME}.exe" "${PRODUCTNAME}"
      ExecWait '"$INSTDIR\${MAINBINARYNAME}.exe" --uninstall-feedback' $0
      ${If} $0 = 10
        StrCpy $DeleteAppDataCheckboxState 1
      ${EndIf}
    ${EndIf}
  ${EndIf}
!macroend

; Launcher'ın bildirim kimliği (src-tauri/src/toast.rs) kullanıcının kayıt defterinden silinir.
!macro NSIS_HOOK_POSTUNINSTALL
  ${If} $UpdateMode <> 1
    DeleteRegKey HKCU "Software\Classes\AppUserModelId\com.patronlauncher.launcher"
  ${EndIf}
!macroend

; Denetim Masası / Windows Ayarlar'da görünen bağlantılar ve açıklamalar (oyuncu yardıma kolayca ulaşsın).
!macro NSIS_HOOK_POSTINSTALL
  WriteRegStr SHCTX "${UNINSTKEY}" "Publisher" "PatronLauncher"
  WriteRegStr SHCTX "${UNINSTKEY}" "URLInfoAbout" "https://patronlauncher.net/support"
  WriteRegStr SHCTX "${UNINSTKEY}" "HelpLink" "https://github.com/PatronLauncher/PatronLauncher"
  WriteRegStr SHCTX "${UNINSTKEY}" "URLUpdateInfo" "https://patronlauncher.net/changelog"
  WriteRegStr SHCTX "${UNINSTKEY}" "Readme" "https://patronlauncher.net/terms"
  WriteRegStr SHCTX "${UNINSTKEY}" "Contact" "https://patronlauncher.net/support - Discord: discord.gg/Rcam5CA4UD"
  WriteRegStr SHCTX "${UNINSTKEY}" "Comments" "Minecraft launcher and PClient. Privacy: https://patronlauncher.net/privacy - Having trouble? Settings > General > Repair"
!macroend
