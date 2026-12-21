# Unstable SMP plugin

Paper 1.21.11 plugin. Replaces the command-block setup: Floating_Belle, the choose-a-side recruiters,
kits (kept on death), mission givers, missions, ranks.

## Build
Needs JDK 21+ and Maven (`mvn -v` to check). In this folder run:

    mvn package

The jar is `target/UnstableSMP-1.0.0.jar`. Drop it in the server's `plugins` folder and restart.

## Set it up in game (as op, standing where each thing should be)
    /unstable set belle              Floating_Belle's spot (also the trigger point)
    /unstable set choose <radius>    center and radius of the choose-a-side zone, e.g. /unstable set choose 10
    /unstable set recruiter_law
    /unstable set recruiter_bandit
    /unstable set giver_law          SargeLAW in the law base
    /unstable set giver_bandit       bandit contact in the bandit base
    /unstable set base_law           where law players land and respawn
    /unstable set base_bandit
    /unstable set arena.law_1        one per mission id in config.yml (law_1..3, bandit_1..3)

## Player commands
    Right-click a recruiter to pick a side (no command)
    /mission             take the next mission (stand near your contact, or right-click them)
    /mission status | abandon

## Admin
    /unstable reload | role <player> <law|bandit|none> | reset <player>

## Notes
- bots.mode ENTITY (default) uses vanilla villagers/mobs, no VexBot needed.
- bots.mode VEXBOT runs the console commands under bots.vexbot in config.yml. Those defaults are guesses; fix them first.
- Bandit kit, bandit contact name, dialogue lines, mission stories and rank names are placeholders. Edit config.yml.

## Build without installing anything (GitHub)
Upload the contents of this folder to a new GitHub repo (pom.xml must be at the top level).
Open the repo's Actions tab, wait for "Build plugin" to finish, open the run, and download
the UnstableSMP artifact. It's a zip with the jar inside.
