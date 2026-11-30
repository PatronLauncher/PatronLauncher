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
