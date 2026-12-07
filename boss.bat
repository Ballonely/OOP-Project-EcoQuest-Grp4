@echo off
REM Developer shortcut: compiles and launches EcoQuest straight into a level's boss fight as the
REM built-in developer account (nothing saved), with auto-respawn on.
REM   boss.bat          Level 1 street - Trash Monster
REM   boss.bat park     Level 2 park   - Litter Beast      (or: boss.bat 2)
REM   boss.bat market   Level 3 market - Waste King        (or: boss.bat 3)
REM   boss.bat beach    Level 4 beach  - Sewage Morphling  (or: boss.bat 4)
REM   boss.bat city     Level 5 city   - Gridlock Golem    (or: boss.bat 5)
REM Add a stage to start later in the fight: the boss phase (1-3), or the wave (1-3) on the beach and city.
REM   boss.bat market 3 Waste King, straight into phase 3
REM   boss.bat beach 2  Sewage Morphling, starting on wave 2
REM   boss.bat city 3   Gridlock Golem, straight into wave 3 (its phase 3 Titan form)
REM The developer account also has these in the Settings and Audio screen, Developer tab (Boss Lab).
REM In game: F1 = developer key guide, F6 = next boss phase / beach wave, F8 = auto-respawn on/off,
REM          F9 = restart at the boss, R = restart.
call "%~dp0run.bat" --boss %1 %2
