# Abacus changelog

## v0.11.5

- **Every question and name box follows your look.** Many of them had stock purple buttons, and stayed light in the dark looks

## v0.11.4

- **Calibrating the camera ruler goes one step at a time.** Instead of a wall of text, a progress bar and one instruction at a time: type your height, lay a known length on the floor, aim at one end, aim at the other, type its real length. Back and Cancel work at each step

## v0.11.3

- Double-tap a word in any text box to select it, like everywhere else on the phone. Before, a double tap only moved the cursor

## v0.11.2

- **The thermometer leads with its own readings.** On phones whose infrared point-and-read sensor is locked by Android to the maker's thermometer app (Pixel Pro), Abacus no longer opens with a panel pointing you to that app. The air, outside weather, battery and heat level it measures itself come first, and the other app is a small optional link at the bottom that says plainly why

## v0.11.1

- **The camera ruler calibrates before it measures.** Every phone's lens and motion sensor differ a little, and the ruler could be off by a lot until checked, so it now asks once for a length you know: lay a tape measure (at least 1 metre or 3 feet) on the floor from your feet, aim at each end and type its real length. It refuses a reference that is too short, too far away or more than twice off, and tells you why. The calibration is kept, shows when and against what it was made, and Calibrate again redoes it

## v0.11.0

- **The camera ruler shows how sure it is.** Every distance, length, area and height now reads like ≈ 1.24 m ± 4 cm, worked out from where you aim (a degree of tilt matters far more near the horizon) and the height you hold the phone at. When the error would swamp the number it says Can't measure reliably instead of showing an exact-looking figure. The old "about 3 to 5 percent" claim is gone
- Copy measurement details: what the ruler used at each tap (lens field of view, aim angle, height, correction, sensor) so a wrong measurement can be checked against a tape
- All ten measuring tools now show at once, wrapping onto a second line, instead of half of them hiding off the side of the screen
- Piecewise functions keep the formula as you wrote it (floor(1 + 499((x-1)/98)^2)) instead of expanding it into long decimals

## v0.10.6

- Temperature: a phone whose infrared sensor is locked to the maker's app, or lists one that never reports, no longer sits on "Aim and wait" forever. After a few seconds it says exactly what is going on (and why) and offers to open the maker's thermometer app; the sensor list shows "Maker's app only" or "No reading"
- Camera ruler: it no longer gives a reading when the phone is aimed almost level (it used to show absurd distances like 60 feet); it tells you to tilt down. The field of view is now read from the camera's own frames (zoom, crop and which lens are in use) instead of assumed, the picture is never cut at the edges, and the screen stays upright while this tool is open (turning the phone sideways used to scramble every point). A new row shows what it is using: the camera's view angle, how far below level you are aimed, and the phone height, with a hint when the angle is poor

## v0.10.5

- Camera ruler: Make it exact. Measure anything whose real length you know, type that length, and Abacus corrects every later measurement (remove it any time). This fixes the common case where the phone height you typed was a little off

## v0.10.4

- Level now notices how the phone is held: standing up in Surface mode (which would read a meaningless 85°) it says so and offers Edge, and lying flat in Edge mode it offers Surface

## v0.10.3

- Temperature on phones with an infrared thermometer (Pixel Pro models): Android only lets the maker's own Thermometer app read that sensor, so Abacus now offers a button that opens it, and asks for the sensor in case your phone ever allows it (the point-at-something view then appears by itself)

## v0.10.2

- Temperature no longer waits forever: it listens to the phone's thermometers for up to 6 seconds with a visible progress line, then says plainly which ones don't report and what the big number is (the air outside where you are, or the phone's own battery), with a spinner while the weather is looked up
- Camera ruler: the field of view now follows the part of the sensor that really takes the picture and the preview is fixed at 4:3, so a tapped spot and its measured spot agree
- Camera ruler: tapping the picture to add a point used an out-of-date phone angle, so points landed in the wrong place (the Add point button was fine); taps now use the live angle
- Camera ruler: it now follows the phone's motion sensors without the compass, so points stay put on the floor instead of drifting near metal, wiring and speakers

## v0.10.1

- Temperature no longer opens with a long note about what the phone can't do: one quiet line, with the readings in view
- Camera ruler: new Distance mode, a range finder that reads how far away a spot on the floor is and holds the reading

## v0.10.0

- The camera ruler is rebuilt. Aim at the floor and tap Add point (or tap the picture): each point stays put on the floor as you move, lines are drawn between them with each length written on it, and a dashed line follows the cross from your last point so you see where the next one will land. Add as many points as you like to measure a path or a room
- Close the shape (or come back to the first point) to get its perimeter and area. Undo takes back the last point, Start again clears everything
- Height of something: mark where it meets the floor, then aim at its top. Distance (a range finder): aim at anything on the floor and read how far away it is, and hold the reading
- It reads the camera's own field of view and the phone's motion sensors, tells you when your hand is shaky and how accurate to expect (about 3 to 5 percent when the phone's height is right)
- Thermal camera: phone cameras cannot see heat, so there is no honest thermal view without a heat sensor. On a phone that shares an infrared sensor the point-at-something panel reads the spot you aim at; Abacus will not draw a made-up thermal picture

## v0.9.0

- The sound meter now measures properly: it uses the A-weighted scale a real sound level meter uses, a steady 1 second average, with the loudest and quietest moments and typical examples next to the number (a quiet room, a conversation, traffic). A note says phone microphones are not calibrated, so treat it as close, not exact
- Temperature has a Point at something panel: on a phone with a real infrared heat sensor it shows the camera with a crosshair and reads the spot you aim at. Other phones get a plain explanation that phone cameras cannot see heat, instead of a made-up number
- Rows that scroll sideways (the tools, chips and filters) now fade at the edge where there is more, show a small arrow you can tap, and nudge once when first shown, so it is clear there is more to scroll to
- Tools tidied: the base converter accepts pasted 0x, 0b and 0o values and only lets in digits that fit, and the tip, discount and loan tools say what to type instead of showing nothing

## v0.8.1

- More ? buttons: the settings that were not obvious now explain in a line or two what they do and why you might want them

## v0.8.0

- The ruler is now a real ruler: it fills the whole screen and starts at the very top edge, so you rest one end of the object against the top of the phone. Centimetres and millimetres run down the left, inches in sixteenths down the right, both at once
- Two red handles mark the ends (drag either, or tap near one to move it), with a light click every centimetre or half inch
- Measure things longer than the phone: "Add and move on" keeps a running total while you walk the phone along
- Checking the scale with a bank card is direct: drag the blue line to the card's end instead of nudging a slider
- Temperature: the phone's own heat sensors are all listed, including a maker's infrared or skin sensor when the phone shares one, and used for the reading
- Temperature outside where you are (opt-in): uses your rough location and the free Open-Meteo weather service, refreshed every 10 minutes, with feels-like and humidity. Phones without an air thermometer (most, including Pixels) now show a real air temperature here
- Camera ruler: each mark uses the steady middle reading of the last moment, so a shaky hand or the press of the button no longer throws the answer off, and it tells you when to hold steadier

## v0.7.1

- The moving background holds still while Battery Saver is on, so it uses next to no power then. It still changes with what the app is doing

## v0.7.0

- The background bubbles follow your answer as you type: none for 0, a few big bubbles for a small number, a fizz of small ones for a big one. A negative answer's bubbles sink, and a mistake pops them all. Each key you press slides a bead along the abacus
- In the spirit level the background leans with the phone: the beads roll to the low end and the bubbles run uphill like the real bubble. The sound meter makes the bubbles fizz with the noise in the room
- The background answers your finger: a tap sends rings out and pops what it lands on, and dragging or scrolling leaves a wake and stirs the scene. Saving, adding, deleting and finishing things send a wave of colour through it, and an error gives a red shudder
- New Measure tools in the Tools tab: a spirit level (flat surface, edge and slope with grade and roof pitch, with Set as zero), an on-screen ruler in centimetres or inches you can check with a bank card, a camera ruler that measures how far away something is and how tall it is, a compass, a thermometer (air temperature and humidity where the phone has the sensors, otherwise the phone's own temperature and heat level), a sound meter, a light meter, a motion meter (gyroscope turning speed and g-force with live graphs), an altimeter that counts the height and floors you climb, and a magnet finder for screws and wires behind walls
- The calculators (Programmer, Dates, Tip & split, Discount, Loan) are under Calculate in the same tab
- The animated background now has a picture of its own behind everything: beads that now and then slide along abacus rods, as if someone were counting. It is faint, so text stays easy to read
- Aqua changes far more through the day: a rose dawn, gold sunrise, turquoise morning, deep azure noon, warm afternoon, orange sunset, violet dusk and a real dark night with the moon shimmering through the water and glowing plankton. Now and then a cloud passes over and the light dims
- Super's space changes with the time of day too: a dark night with brighter stars, a rose dawn, teal morning, cobalt noon and a red and amber sunset
- Opening the app no longer sprays a burst of fast symbols across the background; celebrations are a gentle lift of a few symbols, and only for something you just did

## v0.6.0

- The digits of each answer shoot up through the background when you press equals
- A mistake turns the background a soft red until it is fixed, and a negative answer goes icy blue
- Solve and Graph have their own drifting symbols, and Solve quickens while it works

## v0.5.25

- The symbols drifting in the background are smaller and fainter so they no longer crowd text; selected segments and chips are readable in every look (including Super); the warning banner at the top has a solid backing so its text is easy to read

## v0.5.24

- The animated background is now drawn directly on the screen at full sharpness instead of a small picture stretched up, so it is smooth and no longer looks pixelated; the grain over it is much subtler, and long tab names (like Feedback) shrink to fit instead of being cut off

## v0.5.23

- At night the animated background gets a stronger wash, so text stays easy to read on dark scenes

## v0.5.22

- Each app's animated scene now has its own drifting symbols (maths signs in Abacus, notes in Echo, arrows in Wayfinder and so on), and the scene is a little clearer while text stays easy to read
- Animated backgrounds reworked after your report: they are drawn at a higher resolution and smoothly at 24 frames a second without slowing the app down, and no longer show horizontal lines

## v0.5.21

- Every app window now has the animated scene behind it, in the app's own colour (for example orange water in Abacus, green in Pulse, purple in Scribble), following your Aqua, Bliss or Super look and the real sunrise and sunset. Motion Reduced shows a still picture and Off turns it off

## v0.5.20

- Fixed a gap above the keyboard in screens with a bottom tab bar: the tab bar now steps aside while you type, so you can see what you are writing

## v0.5.19

- Fixed the answer being cut off at the bottom: the answer now shrinks to fit its box and has room below it

## v0.5.18

- Paste LaTeX straight from a chat or paper: `\[ \boxed{ … } \]`, `\begin{cases} … \end{cases}`, `\le`, `\ge`, `\lfloor … \rfloor`, `\lceil … \rceil` and `\text{…}` are all understood
- Piecewise functions: a function with different formulas on different ranges (including chained conditions like 0.25 ≤ x ≤ 1 and "otherwise") is shown piece by piece with sample values and where it jumps, and opens in Graph
- Pasting into Calculate sends anything that is not plain arithmetic to Solve, so a pasted function is never squeezed onto the keypad

## v0.5.17

- Settings are grouped under clear headings: calculator, keypad and display, history

## v0.5.16

- New settings: which tab opens first, and keep the screen on

## v0.5.15

- Stays upright on phones because the keypad is not usable sideways. Turn on Rotate with the phone in Settings to change that
- Text size and accent colour chosen in Control Room now apply here

## v0.5.14

- New settings for digits shown in answers, key tick, answer text size and how many calculations are remembered

## v0.5.13

- Loading screens now say what they are doing instead of showing a bare spinner
- Wording tidied so no sentence needs a dash

## v0.5.12

- Empty converter results show dots while there is nothing to convert yet

## v0.5.11

- The result now stays on one line and shrinks to fit, so long fractions fit inside the display instead of getting clipped. Header buttons are slimmer to give the number room

## v0.5.10

- New fraction toggle (1/3) in the display: switch results between exact fractions (“1/3 ≈ 0.333”) and decimals only, also in Settings

## v0.5.9

- Calculator now shows fractions: results like 1/3 display as “1/3 ≈ 0.333333333333” instead of decimal only
- Fixed the RAD/DEG (and Basic/Scientific) toggle not responding. Now it is a proper button with a full touch target

## v0.5.8

- Lighter on the battery: in the Super look the drifting sparkles settle after a few seconds without a touch (the next tap wakes them), so a screen you're reading no longer redraws 25 times a second

## v0.5.7

- Changing the look in Control Room now restyles this app's widgets straight away, with no refresh or restart

## v0.5.6

- Widgets: choose the title colour in each widget's settings (automatic, white, dark, Aqua blue, Super pink or gold), on top of the background looks

## v0.5.5

- Widgets can now match your look: new Bliss blue and Super neon backgrounds, and “Match my Wonderdesk look” follows whatever Control Room is set to

## v0.5.4

- New Tools tab: programmer number bases (hex, octal, binary, bitwise AND/OR/XOR and shifts), days between dates and date maths, tip and bill splitting, discounts with tax, and loan or mortgage repayments. Tap any result to copy it
- Fixes from a full round of stress testing on every screen

## v0.5.3

- Tap the tab you're already on to glide back to the top of its list

## v0.5.2

- Keys give a light tap you can feel
- Smoother everywhere: new screens, tabs and Settings ease in instead of snapping, and buttons, tabs, chips and switches give a light tap you can feel (following your phone's touch-feedback setting)
- Android's predictive back: the back gesture shows a live preview of where you're going
- Fixed a graph crash when the graph area was very short
- Super look: tap sparkles now match Bliss Player: soft glowing sparks with trails, drifting rainbow colours and a faint aurora, instead of big solid circles

## v0.5.1

- Much faster and smoother: the app is now built optimised (the way Play Store apps are), so screens open quicker, scrolling is fluid and the APK is about a quarter of the size
- Screens and lists no longer decode pictures on the main thread, and skip redrawing parts that didn't change

## v0.5.0

- Polish and stability fixes from the suite-wide test pass
- Works properly in landscape: tabs move to a rail at the side so the content keeps its height, and screens that ran out of room now scroll
- If the app ever crashes it says so next time it opens and offers to send a report (only the error, app version and phone model, with file names and links removed). Turn on automatic sending in Control Room › Wonderdesk
- Lists can no longer crash when two items share a name

## v0.4.0

- Graphing rebuilt to rival Desmos: as many expressions as you like, y = and x = curves, polar r = θ, parametric curves, points, implicit equations like x² + y² = 16, shaded inequalities and sliders
- Roots, turning points and intersections are marked; tap a curve to trace it
- Very large and small conversions read like 6.2 × 10⁻⁷ instead of 6.2×10^-7
- New Calculator widget that works right on the home screen
- If the app ever crashes or freezes, a report goes to Control Room so it can be shared and fixed
- App icon art is larger and fills its tile without being cut off

## v0.3.1

- Type or paste anything into the new Solve tab: plain maths, symbols copied from a web page, LaTeX, or phrases like “derivative of x² sin x” and “15% of 80”
- Abacus works out what to do on its own (calculate, solve, graph, expand, factor, differentiate or integrate), or pick one yourself
- Show work: step-by-step working for arithmetic, equations, derivatives and integrals, plus a short explanation of how the method works
- y = … and f(x) = … go straight to the graph; systems of lines are drawn together
- A hardware or Bluetooth keyboard types straight into the calculator, and Paste works on both tabs
- Graphs pan and zoom smoothly: each function is compiled once instead of being re-read for every point
- Solving runs in the background, so typing never lags
- App icon redrawn so nothing is cut off: round icons fill the space, the rest sit on an Aqua tile
- Smoother and lighter on the battery: the window background no longer animates, tap effects sleep until you tap, and nothing ticks while the app is in the background
- Opening the app no longer waits on Control Room to read the suite look

## v0.3.0

- Full scientific calculator with backspace, live answers and history
- Algebra: exact linear and quadratic roots, systems, factoring, derivatives and integrals with steps
- Graph up to three functions with pan, zoom and trace
- Unit converter with 12 categories
