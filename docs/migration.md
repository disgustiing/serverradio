# Руководства по миграции

## Обычная миграция
Миграция типичного мода, который не использует ничего особенного, кроме Minecraft Forge и нескольких библиотечных зависимостей.
Для core-плагина, Mixins, шейдинга, access transformers, ASM и т.п. понадобятся дополнительные шаги.
Если чего-то не хватает в этом документе — будем рады вашим предложениям/вкладу.

1. Скопируй и замени все файлы из [шаблона](https://github.com/GTNewHorizons/ExampleMod1.7.10/releases/download/master-packages/migration.zip) в своём репозитории, кроме `build.gradle`
2. Скопируй все репозитории из своего `build.gradle(.kts)` в `repositories.gradle`
3. Скопируй все зависимости из своего `build.gradle(.kts)` в `dependencies.gradle`
4. Замени свой `build.gradle(.kts)` на `build.gradle` из шаблона. Если у тебя есть свои таски/конфигурации, которых нет в шаблоне — перенеси их в `addon.gradle`. Он подключится автоматически, если присутствует.
5. Адаптируй `gradle.properties` под свой мод
6. Убедись, что `src/main/resources/mcmod.info` содержит `${modId}`, `${modName}`, `${modVersion}` и `${minecraftVersion}`
7. Реимпортируй проект в IDE (например, перезапусти с чисткой кэшей в IntelliJ IDEA)
8. Запусти `./gradlew clean setupDecompWorkspace`

## Конфигурация Mixin
Для справки посмотри [ветку с примером конфигурации mixin](https://github.com/GTNewHorizons/ExampleMod1.7.10/tree/example-mixins) шаблона.

1. Вынеси настройки пакета mixin и плагина из `mixins.yourModId.json` в `gradle.properties`
2. Реализуй MixinPlugin по образцу из справочной ветки
3. Удали mixins.mymodid.json
