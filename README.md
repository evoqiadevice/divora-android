# Evoqia для iPhone

Клиент удалённого рабочего стола на основе Moonlight iOS (GPLv3). Исходный проект и лицензия: https://github.com/moonlight-stream/moonlight-ios/tree/02dc9780496eeeac6d01c8bbdccb8b6fe71ef28a. Изменения названия и идентификатора воспроизводятся скриптом build-ios.sh.

На Mac с Xcode запустите bash build-ios.sh. Для установки на личный iPhone откройте build/moonlight/Moonlight.xcodeproj, выберите схему Moonlight, свой iPhone и команду разработчика в Signing & Capabilities. Укажите свой уникальный Bundle Identifier и нажмите Run. Сборка GitHub Actions без подписи предназначена для последующего подписания.

Для доступа через интернет подключите ПК и iPhone к одной сети Tailscale, добавьте адрес ПК в клиенте и подтвердите сопряжение в Sunshine. Выберите Desktop. Используйте открытую на ПК панель Evoqia для переключения между окнами.
