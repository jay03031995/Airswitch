# Room, Hilt and Compose ship their own consumer rules.
# Keep the notification-listener, tile and receivers that the system binds by name.
-keep class app.airswitch.service.** { *; }
-keep class app.airswitch.notifications.ActionReceiver { *; }
