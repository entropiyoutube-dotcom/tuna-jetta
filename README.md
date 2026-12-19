# Tuna Jetta

2013 Jetta'daki Android multimedya ekranı için kendi ana ekran (launcher) uygulaması.

## Araca kurulum

Aracın tarayıcısına şunu yaz, APK iner:

```
is.gd/tunajetta
```

İndirilen dosyaya dokun ve kur. Ana ekran tuşuna basıp **Jetta**'yı seç, **Her zaman** de.

## İçindekiler

| Dosya | Ne işe yarar |
|---|---|
| `Jetta-Launcher.apk` | Ana uygulama (v0.4.1) |
| `ek/Terminal-Emulator.apk` | Android Terminal Emulator, açık kaynak (Apache 2.0, lisans `ek/` içinde) |
| `ek/Material-Files-zip-acici.apk` | Material Files: dosya yöneticisi ve zip açıcı, açık kaynak (GPL 3.0, lisans `ek/` içinde, kaynak kodu: https://github.com/zhanghai/MaterialFiles) |
| `kaynak/` | Jetta'nın kaynak kodu ve derleme betiği |

Ek uygulamalar F-Droid'deki resmi derlemelerin aynısıdır.

## CarPlay

CarPlay uygulamaları (AutoKit, ZLink) başka şirketlere ait olduğu için bu depoda yok.

- **AutoKit** (Carlinkit dongle ile çalışır): Jetta > Araçlar > **AutoKit indir (resmi)** düğmesi, Carlinkit'in kendi sunucusundan indirir.
- **ZLink**: Ekranı satan firmadan iste.

## Neler var

- Karşılama animasyonu (açılışta ve ekran uyanınca)
- Premium ana ekran, 9 uygulama tuşu (basılı tutunca istediğin uygulamaya bağlanır)
- Her ekranda üstte sabit ses barı (menüden aç/kapa, sağdaki okla küçülüp büyür)
- 20:00–07:00 otomatik gece modu
- Yolculuk: günlük km, sürüş süresi, ortalama ve en yüksek hız, son 7 gün, sıfırla
- Saat ekranı
- Kendi duvar kağıdını seçme (menü > Duvar kağıdı seç)
- Sola kaydırınca tüm yüklü uygulamalar (basılı tutunca uygulama bilgisi)
- Araçlar: tanı raporu, mini terminal, APK yükleyici, kısayollar

Montserrat yazı tipi SIL Open Font License ile kullanılmıştır (`kaynak/assets/Montserrat-OFL.txt`).
