package com.slamj.stadig

/**
 * What there is to train. A ladder goes from easy to hard, and Progress.kt moves you along it.
 * To add equipment later, add steps or a new ladder here and a picture with the same id in figures.txt.
 * Never change the id of a step: saved progress points to it.
 */
class Step(
    val id: String, val name: String, val lo: Int, val hi: Int, val how: String,
    val seconds: Boolean = false, val sides: Boolean = false, val poses: List<Pose> = emptyList(),
) {
    val unit get() = if (seconds) 5 else 1
    fun amount(n: Int) = (if (seconds) "$n seconds" else "$n times") + if (sides) " each side" else if (poses.isNotEmpty()) " for each pose" else ""
}

class Ladder(val id: String, val name: String, val why: String, val steps: List<Step>, val band: Boolean = false, private val careful: Boolean = false) {
    /** Where the progress is kept. The careful version has its own, so switching never touches the other. */
    val key get() = id + if (careful) "/careful" else ""
    fun careful(steps: List<Step>) = Ladder(id, name, why, steps, band, true)
    fun index(step: String) = steps.indexOfFirst { it.id == step }.coerceAtLeast(0)
}

class Pose(val id: String, val name: String, val how: String, val sides: Boolean = false, val times: Int = 1)

private fun reps(id: String, name: String, lo: Int, hi: Int, how: String) = Step(id, name, lo, hi, how)
private fun repsEach(id: String, name: String, lo: Int, hi: Int, how: String) = Step(id, name, lo, hi, how, sides = true)
private fun hold(id: String, name: String, lo: Int, hi: Int, how: String) = Step(id, name, lo, hi, how, seconds = true)
private fun holdEach(id: String, name: String, lo: Int, hi: Int, how: String) = Step(id, name, lo, hi, how, seconds = true, sides = true)

val STRENGTH = listOf(
    Ladder("legs", "Legs", "For stairs, hills and getting out of a chair.", listOf(
        reps("chair-squat", "Chair squat", 8, 15, "Sit down slowly until you touch the chair, then stand up briskly. Push through your whole foot and keep your knees in line with your toes."),
        reps("squat", "Squat", 8, 20, "Sit back as if there were a chair. Go as low as you can with your heels down and your back long. Slowly down, briskly up."),
        repsEach("split-squat", "Split squat", 6, 12, "Take one long step and stay there. Lower the back knee straight down, then push up through the front heel. Hold a wall if you wobble."),
        repsEach("reverse-lunge", "Reverse lunge", 6, 12, "Step back, lower the back knee almost to the floor, then push through the front heel to stand up again."),
        repsEach("raised-split-squat", "Raised split squat", 6, 12, "Rest the top of your back foot on a steady chair against a wall. Lower straight down. The front leg does the work."),
        repsEach("one-leg-sit", "One-leg chair squat", 3, 8, "Hold one foot off the floor. Sit down slowly on one leg and stand up on the same leg."),
    )),
    Ladder("push", "Push", "For chest, shoulders and arms, and for catching yourself.", listOf(
        reps("wall-push-up", "Wall push-up", 8, 20, "Hands on the wall at chest height. Move your whole body as one straight line."),
        reps("counter-push-up", "Counter push-up", 8, 15, "Hands on a kitchen counter or other edge that cannot move. Bring your chest to the edge with a straight body."),
        reps("knee-push-up", "Knee push-up", 6, 15, "Straight line from knees to head. Elbows point back at an angle, not out to the sides."),
        reps("push-up", "Push-up", 4, 15, "Straight line from heels to head. Squeeze your belly and buttocks so your hips do not sag."),
        reps("slow-push-up", "Slow push-up", 4, 12, "Take three seconds down, wait one second just above the floor, then push up."),
        reps("feet-raised-push-up", "Feet-raised push-up", 4, 15, "Feet on a steady chair against a wall. Keep your body straight and lower your chest to the floor."),
    )),
    Ladder("hips", "Hips", "For the buttocks and the back of the legs, which carry your walk and protect your back.", listOf(
        reps("bridge", "Glute bridge", 10, 20, "Feet flat, hip width apart. Lift your hips by squeezing your buttocks, wait a second, lower slowly."),
        repsEach("marching-bridge", "Marching bridge", 6, 12, "Stay up in the bridge. Lift one foot, put it down, then the other. Your hips stay level."),
        repsEach("one-leg-bridge", "One-leg bridge", 6, 12, "One foot on the floor, the other leg long. Lift your hips without letting one side drop."),
        repsEach("one-leg-hinge", "One-leg hinge", 6, 12, "Tip forward from the hip while the other leg goes back. Keep your back flat and the standing knee soft."),
        repsEach("chair-bridge", "One-leg bridge on a chair", 6, 12, "One heel on a steady chair against a wall, the other leg up. Press the heel down and lift your hips."),
    )),
    Ladder("back", "Upper back", "For standing tall. Without equipment this is the hardest part to train, so do it slowly.", listOf(
        reps("wall-slide", "Wall slide", 8, 15, "Back, head and arms against the wall. Slide your arms up and down and keep them touching the wall."),
        reps("chest-lift", "Chest lift", 8, 15, "On your belly, arms by your sides. Lift your chest a little, pull your shoulder blades together, look at the floor."),
        reps("w-press", "W to Y", 8, 15, "On your belly, chest and arms just off the floor. Press your arms from a W to a Y and pull them back."),
        hold("superman", "Long chest lift", 10, 40, "On your belly, arms stretched out in front. Lift arms and chest a little and leave your legs on the floor. Look at the floor and keep breathing."),
        hold("reverse-plank", "Reverse plank", 10, 40, "Hands under your shoulders. Press your hips up until your body is straight and open your chest."),
    )),
    Ladder("pull", "Upper back with a band", "For pulling, carrying and standing tall. This takes the place of the upper back exercises without a band.", listOf(
        reps("band-pull-apart", "Band pull-apart", 8, 20, "Hold the band in front of your chest with long arms. Pull it apart until your arms are wide, then go back slowly."),
        reps("band-seated-row", "Seated band row", 8, 20, "Sit tall with the band around your feet. Check that it cannot slip off. Pull your elbows back along your ribs."),
        reps("band-pull-down", "Band pull-down", 8, 15, "Hold the band above your head. Pull it apart and down to your upper chest, then go back up slowly."),
        reps("band-bent-row", "Bent-over band row", 8, 15, "Stand on the band, tip forward from the hips with a flat back. Pull your hands to your ribs. A thicker band or a shorter grip makes it harder."),
        repsEach("band-one-arm-row", "One-arm band row", 8, 15, "One long step, the front foot on the band, the other hand on your thigh. Pull your hand to your hip. Too easy? Take a thicker band."),
    ), band = true),
    Ladder("core", "Core", "For a middle that protects your back when you lift and twist.", listOf(
        repsEach("dead-bug", "Dead bug", 6, 12, "Press your lower back into the floor. Stretch out one arm and the opposite leg, come back, change sides."),
        repsEach("bird-dog", "Bird dog", 6, 12, "On hands and knees, stretch one arm and the opposite leg. Wait two seconds and keep your hips level."),
        hold("knee-plank", "Knee plank", 15, 45, "Elbows under your shoulders. Straight line from knees to head, and breathe."),
        hold("plank", "Plank", 20, 60, "Elbows under your shoulders. Straight line from heels to head. Stop when your hips begin to sag."),
        holdEach("knee-side-plank", "Side plank on knees", 15, 40, "Elbow under your shoulder, knees bent with your feet behind you. Lift your hips and make yourself long."),
        holdEach("side-plank", "Side plank", 15, 45, "Elbow under your shoulder, feet stacked. Lift your hips until your body is straight."),
    )),
    Ladder("balance", "Balance", "To not fall. Balance fades with age unless you practise it.", listOf(
        holdEach("heel-to-toe", "Heel to toe", 15, 40, "Put one foot right in front of the other, heel against toes. Stand near a wall and look at one point."),
        holdEach("one-leg-stand", "One-leg stand", 10, 45, "Lift one foot. Stand tall near a wall and only touch it when you need to."),
        holdEach("head-turns", "One leg, turning your head", 10, 30, "Stand on one leg and slowly look left and right. Stay near a wall."),
        repsEach("one-leg-reach", "One-leg reach", 5, 10, "Stand on one leg, bend the knee and reach the other foot far forward. Tap the floor lightly and come back."),
        holdEach("one-leg-closed", "One leg, eyes closed", 5, 30, "Stand in a corner or with a wall within reach. Lift one foot, then close your eyes."),
    )),
    Ladder("calves", "Calves", "For a strong push in every step.", listOf(
        reps("calf-raise", "Calf raise", 10, 25, "Fingertips on the wall. Rise as high as you can, wait a second, lower slowly."),
        repsEach("two-up-one-down", "Two up, one down", 6, 15, "Rise on both feet, lift one, and lower slowly on the other."),
        repsEach("one-leg-calf-raise", "One-leg calf raise", 6, 20, "Rise as high as you can on one foot. Use the wall only for balance."),
    )),
    Ladder("floor", "Getting up", "To get down to the floor and back up on your own, all your life.", listOf(
        repsEach("chair-get-up", "Get up with a chair", 3, 6, "Kneel on one knee, hands on a steady chair. Press into the chair and the front foot and stand up."),
        repsEach("kneel-to-stand", "Kneel to stand", 5, 10, "From one knee to standing without a chair. Push through the front heel. Use a cushion under the knee."),
        reps("down-and-up", "All the way down and up", 3, 8, "Stand, kneel, hands and knees, belly on the floor, and back up the same way."),
        reps("one-hand-get-up", "Sit and stand, one hand", 2, 6, "Sit down on the floor with your feet close, and stand up again. One hand may help."),
        reps("no-hands-get-up", "Sit and stand, no hands", 2, 8, "Sit down on the floor and stand up again without hands. Lean forward and reach with your arms."),
    )),
)

private val child = Pose("child", "Child's pose", "Sit back on your heels, stretch your arms and let your forehead sink. Cushion under your hips if you like.")
private val catCow = Pose("cat-cow", "Cat and cow", "Breathe out and round your back. Breathe in and lift your chest.")
private val sphinx = Pose("sphinx", "Sphinx", "Elbows under your shoulders. Pull your chest forward and relax your buttocks.")
private val puppy = Pose("puppy", "Puppy pose", "Hips over your knees, walk your hands forward and let your chest sink.")
private val bridgePose = Pose("bridge-pose", "Bridge pose", "Press your feet down and lift your hips. Breathe into your chest.")
private val knees = Pose("knees-to-chest", "Knees to chest", "Hug your knees and let your lower back get heavy.")
private val twist = Pose("lying-twist", "Lying twist", "Let both knees sink to one side and look the other way. Both shoulders stay down.", sides = true)
private val rest = Pose("rest", "Rest", "Lie still and let your breath come and go.", times = 2)
private val wallLegs = Pose("legs-up-wall", "Legs up the wall", "Hips close to the wall, legs up, arms loose.", times = 2)
private val reach = Pose("reach", "Upward reach", "Feet steady, reach up, shoulders away from your ears.")
private val fold = Pose("fold", "Forward fold", "Bend your knees as much as you need and let your head hang.")
private val halfLift = Pose("half-lift", "Half lift", "Hands on your shins, long flat back, look at the floor.")
private val lowLunge = Pose("low-lunge", "Low lunge", "Back knee on the floor. Let your hips sink forward and reach up.", sides = true)
private val downDog = Pose("down-dog", "Downward dog", "Push the floor away and lift your hips. Bent knees are fine, a long back matters more.")
private val cobra = Pose("cobra", "Cobra", "Lift your chest with your back more than your hands. Elbows stay bent.")
private val warrior1 = Pose("warrior-1", "Warrior one", "Long step, front knee over the ankle, back heel down, arms up.", sides = true)
private val warrior2 = Pose("warrior-2", "Warrior two", "Bend the front knee over the ankle, arms wide, look over your front hand.", sides = true)
private val triangle = Pose("triangle", "Triangle", "Straight legs. Reach over the front leg, put your hand on the shin and open your chest.", sides = true)
private val sideAngle = Pose("side-angle", "Side angle", "Forearm on the front thigh, other arm over your ear. One long line from foot to hand.", sides = true)
private val tree = Pose("tree", "Tree", "Foot on the calf or thigh, never on the knee. Near a wall, and your toes may stay on the floor. Look at one point.", sides = true)
private val chairPose = Pose("chair-pose", "Chair pose", "Sit back as if on a chair, arms up, weight on your heels.")
private val seatedFold = Pose("seated-fold", "Seated forward fold", "Legs long, or knees a little bent. Lean forward from the hips.")
private val garland = Pose("garland", "Deep squat", "Feet a bit wider than your hips, sink down. Put a rolled towel under your heels if they lift.")
private val pigeon = Pose("pigeon", "Pigeon", "Front shin across, back leg long. Cushion under the hip. Leave it out if your knee complains.", sides = true)
private val warrior3 = Pose("warrior-3", "Warrior three", "Tip forward on one leg until you are one long line. Soft standing knee.", sides = true)
private val boat = Pose("boat", "Boat", "Lean back, chest open, legs up. Bend your knees when your back gets round.")
private val crescent = Pose("crescent", "High lunge", "Long step, back heel up and back knee off the floor, arms up.", sides = true)

private fun level(id: String, name: String, how: String, vararg poses: Pose) = Step(id, name, 20, 45, how, seconds = true, poses = poses.toList())

val YOGA = Ladder("yoga", "Yoga", "For joints that move freely and a calm head.", listOf(
    level("yoga-1", "On the floor", "Gentle and close to the ground.", child, catCow, puppy, sphinx, child, bridgePose, knees, twist, rest),
    level("yoga-2", "First standing poses", "Folding, reaching and the first lunge.", catCow, reach, tree, fold, halfLift, fold, lowLunge, downDog, sphinx, child, bridgePose, twist, rest),
    level("yoga-3", "Warriors", "Strong legs and open hips.", catCow, downDog, fold, reach, tree, chairPose, fold, lowLunge, warrior2, downDog, cobra, child, seatedFold, twist, rest),
    level("yoga-4", "Triangle and tree", "Longer lines and balance.", catCow, downDog, fold, reach, warrior1, warrior2, triangle, tree, garland, downDog, cobra, child, seatedFold, twist, rest),
    level("yoga-5", "Deep hips", "High lunges, side angle and pigeon.", catCow, downDog, crescent, warrior2, sideAngle, triangle, tree, garland, downDog, cobra, pigeon, bridgePose, seatedFold, twist, wallLegs),
    level("yoga-6", "Strong and balanced", "Balance on one leg and a strong middle.", catCow, downDog, chairPose, fold, crescent, warrior1, warrior3, sideAngle, triangle, tree, garland, boat, cobra, pigeon, bridgePose, seatedFold, twist, wallLegs),
))

val LADDERS = STRENGTH + YOGA

/**
 * Left out with osteoporosis: a rounded or strongly twisted back, bending forward under load, long levers on the spine, and the
 * exercises where a fall is most likely. Chosen as if there may be an old fracture in the spine, because many people do not know of theirs.
 */
val NOT_CAREFUL = setOf(
    "raised-split-squat", "one-leg-sit", "feet-raised-push-up", "one-leg-hinge", "chair-bridge", "superman", "reverse-plank",
    "band-seated-row", "band-bent-row", "band-one-arm-row", "side-plank", "one-leg-reach", "one-leg-closed", "one-hand-get-up", "no-hands-get-up",
    "cat-cow", "child", "fold", "half-lift", "seated-fold", "knees-to-chest", "boat", "lying-twist", "garland", "down-dog", "pigeon",
    "triangle", "side-angle", "warrior-3", "crescent", "hip-circle",
)

val CAREFUL_STRENGTH = STRENGTH.map { l -> l.careful(l.steps.filter { it.id !in NOT_CAREFUL }) }

private val ankles = Pose("ankle-rock", "Ankle rocks", "Fingertips on the wall. Rise onto your toes, then rock back and lift your toes.")
private val chest = Pose("chest-stretch", "Chest stretch", "Hands together behind your back. Stand tall and pull your shoulders back.")
private val calf = Pose("calf-stretch", "Calf stretch", "Hands on the wall, one leg back. Keep the back heel down and the knee straight.", sides = true)

/** The same six levels with a long back all the time: standing, balance, opening the chest and strengthening the back. */
val CAREFUL_YOGA = YOGA.careful(listOf(
    level("yoga-1", "Tall and open", "Standing tall, then gentle back work on the floor.", reach, ankles, chest, puppy, sphinx, bridgePose, sphinx, bridgePose, rest),
    level("yoga-2", "First balance", "Tree by the wall and the first lunge.", reach, ankles, tree, chest, calf, lowLunge, puppy, sphinx, bridgePose, rest),
    level("yoga-3", "Strong legs", "Chair pose and warrior two.", reach, tree, chairPose, chest, warrior2, calf, lowLunge, puppy, cobra, bridgePose, rest),
    level("yoga-4", "Warriors", "Both warriors with a long back.", reach, chairPose, tree, warrior1, warrior2, chest, calf, lowLunge, puppy, sphinx, cobra, bridgePose, rest),
    level("yoga-5", "Longer standing", "More time on your feet.", reach, ankles, chairPose, tree, warrior1, warrior2, chairPose, chest, calf, lowLunge, puppy, cobra, bridgePose, wallLegs),
    level("yoga-6", "Strong and steady", "Everything together.", reach, ankles, chairPose, tree, warrior1, warrior2, chairPose, tree, chest, calf, lowLunge, puppy, cobra, bridgePose, cobra, bridgePose, wallLegs),
))

val WARM_UP = listOf(
    Pose("march", "March on the spot", "Lift your knees and swing your arms."),
    Pose("arm-sweep", "Arm sweeps", "Big slow arcs from your thighs to above your head."),
    Pose("hip-circle", "Hip circles", "Hands on your hips. Draw big slow circles, and change direction halfway."),
    Pose("ankle-rock", "Ankle rocks", "Fingertips on the wall. Rise onto your toes, then rock back and lift your toes."),
    Pose("cat-cow", "Cat and cow", "Round your back, then lift your chest."),
    Pose("wrist-rock", "Wrist rocks", "On hands and knees, rock gently forward over your hands and back."),
    Pose("chair-squat", "Easy squats", "Only as low as feels good."),
)

/** After strength, when you are warm. Long stretches do more here than before. */
val COOL_DOWN = listOf(
    Pose("calf-stretch", "Calf stretch", "Hands on the wall, one leg back. Keep the back heel down and the knee straight.", sides = true),
    Pose("low-lunge", "Hip stretch", "Back knee on the floor. Let your hips sink forward and reach up.", sides = true),
    Pose("chest-stretch", "Chest stretch", "Hands together behind your back. Lift your chest and pull your shoulders back."),
    Pose("seated-fold", "Back of the legs", "Legs long, or knees a little bent. Lean forward from the hips."),
)

/** Things you can switch off for a while. For osteoporosis there is more: [NOT_CAREFUL]. The app then takes an easier exercise without them, or leaves it out. */
enum class Avoid(val label: String, vararg val ids: String) {
    KNEELING("Kneeling", "knee-push-up", "knee-plank", "knee-side-plank", "bird-dog", "chair-get-up", "kneel-to-stand", "down-and-up", "child", "cat-cow", "puppy", "low-lunge", "pigeon", "wrist-rock"),
    HANDS("Weight on my hands", "counter-push-up", "knee-push-up", "push-up", "slow-push-up", "feet-raised-push-up", "reverse-plank", "bird-dog", "chair-get-up", "down-and-up", "one-hand-get-up", "cat-cow", "down-dog", "cobra", "wrist-rock"),
    KNEES("Deep knee bends", "squat", "split-squat", "reverse-lunge", "raised-split-squat", "one-leg-sit", "one-leg-reach", "chair-get-up", "kneel-to-stand", "down-and-up", "one-hand-get-up", "no-hands-get-up", "child", "chair-pose", "garland", "low-lunge", "pigeon", "warrior-1", "warrior-2", "side-angle", "crescent"),
    BENDING("Rounding my back", "cat-cow", "child", "fold", "seated-fold", "knees-to-chest", "boat"),
}

/** A small test every month. It shows whether the training works for what matters: getting older well. */
class Test(val id: String, val figure: String, val name: String, val how: String, val good: String, val unit: String, val kind: Kind, val lessIsBetter: Boolean = false, val options: List<String> = emptyList()) {
    enum class Kind { COUNT, STOPWATCH, CHOICE }
    fun show(v: Int) = if (kind == Kind.CHOICE) options.getOrElse(v) { "" } else "$v $unit"
}

val TESTS = listOf(
    Test("chair", "chair-stand", "Chair stands in 30 seconds", "Arms crossed on your chest. Stand up fully and sit down again as often as you can in 30 seconds.",
        "Leg strength. For age 60 to 64, the American health agency CDC calls fewer than 12 (women) or 14 (men) below average.", "stands", Test.Kind.COUNT),
    Test("leg", "one-leg-stand", "Stand on one leg", "Eyes open, near a wall, on your weaker leg. Stop when you touch something or the other foot comes down.",
        "Balance. Ten seconds is a mark to stay well above. The test ends at 60.", "seconds", Test.Kind.STOPWATCH),
    Test("getup", "no-hands-get-up", "Down to the floor and up", "Sit down on the floor and stand up again. Count every hand, forearm or knee that you lean on, on the way down and up. Have a chair near.",
        "Strength, balance and suppleness together. Fewer is better.", "", Test.Kind.CHOICE, lessIsBetter = true,
        options = listOf("No support", "1 support", "2 supports", "3 supports", "4 supports", "5 or more")),
    Test("reach", "fold", "Reach for your toes", "Stand with straight legs and fold forward slowly. How far do your fingertips come?",
        "Suppleness of your back and legs.", "", Test.Kind.CHOICE,
        options = listOf("Knees", "Shins", "Ankles", "Toes", "Floor")),
)
