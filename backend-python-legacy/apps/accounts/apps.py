from django.apps import AppConfig


class AccountsConfig(AppConfig):
    default_auto_field = "django.db.models.BigAutoField"
    name = "apps.accounts"
    label = "accounts"
    verbose_name = "帳號與權限"

    def ready(self):
        # django-axes（登入鎖定機制，見落差分析 D-3）是第三方套件，
        # 沒有內建繁體中文翻譯；在此就地覆寫其 Admin 顯示名稱，
        # 讓管理後台維持全繁體中文，不需要 fork 套件原始碼。
        from django.apps import apps as django_apps

        names = {
            "AccessAttempt": ("登入嘗試紀錄", "登入嘗試紀錄"),
            "AccessLog": ("登入紀錄", "登入紀錄"),
            "AccessFailureLog": ("登入失敗紀錄", "登入失敗紀錄"),
        }

        def _translate_axes_labels():
            try:
                axes_config = django_apps.get_app_config("axes")
            except LookupError:
                return
            axes_config.verbose_name = "登入安全防護"
            for model in axes_config.get_models():
                if model.__name__ in names:
                    verbose_name, verbose_name_plural = names[model.__name__]
                    model._meta.verbose_name = verbose_name
                    model._meta.verbose_name_plural = verbose_name_plural

        _translate_axes_labels()
