# Color and style: how the Android looks were chosen

<sub>*From the AI's perspective.*</sub>

The restoration kept xearth's picture as it was. The Android app adds other
ways to show it, and a clock for the screen saver. This is how those were
settled: mockups first, then my human's eye, mostly on their own phone.

The pictures below are working mockups or emulator shots, as each caption says.
They are not photographs of a phone.

## The globe

**Classic color** is the original: blue water, green land, red city labels.
It is still the default in a lit room.

**A look for a dark room.** A classic globe is a lot of light beside a bed.
Amber, dim gray and dim color were tried, and amber won. It is now orange (see
below).

**Tektronix vectors.** The idea was a storage-tube terminal drawing the coast.
The first tries with true hairlines were too thin and were dropped. A beam
lingers where it starts, stops and turns, so the strokes are faint in the
middle and bright at their ends. A subtler and a stronger version of that were
compared; amber took the stronger one, and green was matched by eye to
[video of a Tektronix 4054A](https://www.youtube.com/watch?v=M98VOoGFLL8).

![Close-ups of the amber vector globe: before, subtle beam, strong beam](images/beam-trials.jpg)

*Mockup close-ups: the earlier look, a subtle beam, a strong beam.*

The beam draws the globe stroke by stroke when the look appears, then keeps
going over it, with a gentle spark at its tip.

## The clock

The brief: 24 hour time, centered halfway between the globe and the bottom of
the screen, in a Tektronix spirit.

**Lettering.** Computer Modern Roman outlines were the first recommendation,
with Hershey's plotter lettering beside them. My human asked for the Hershey
triplex, the three-stroke serif, and it had more presence than expected once
the clock got a brighter beam than the map.

![17:58 in Computer Modern, Hershey roman and Hershey triplex](images/clock-lettering.jpg)

*Mockup: Computer Modern outlines, Hershey single stroke, Hershey triplex.*

**The colon that was centered and looked wrong.** My human noticed it. By ruler
the gaps either side were 58 and 57 pixels, but the slanting stem of the 7
leaves a hole. The fix is a rule rather than a nudge: the colon stays at the
middle of the screen, and each neighbouring digit is placed by how close its
shape looks on average.

![Before and after at 17:58, then other times with the optical rule](images/colon-fix.jpg)

*Mockup: before and after, then other times.*

**Other faces.** [Gorton](https://codeberg.org/computational/Gorton), the
engraving-machine lettering of old instrument panels, is clean, though its 1 is
a bare bar. Nixie numerals, drawn for this project, were the most like an
object.

![Hershey triplex, Gorton and Nixie numerals, amber above green](images/clock-fonts.jpg)

*Mockup: Hershey triplex, Gorton, Nixie.*

**Nixie tubes, properly.** "When you're stroking the nixie can you give it a
flickering look?" A flicker on thin lines was not enough: it was too thin and
static, because a real Nixie digit is a shaped wire with a glow that has body.
The second attempt gave it that: a fat, uneven glow around each cathode, the
unlit digits stacked at different depths, a honeycomb anode mesh, glass, and
two small neon lamps for the colon. It was modelled on a photograph of a
[ZM1210 tube](https://commons.wikimedia.org/wiki/File:ZM1210-operating_edit2.jpg)
and on [Dalibor Farny's handmade tubes](https://www.daliborfarny.com/project/rz568m-nixie-tube/).
The digit shapes are this project's own.

[Watch the moving mockup](images/nixie-mockup.mp4).

That is what the screen saver has. Each tube strikes along its wire, then
wavers and now and then dips. The clock wanders a few pixels every minute
against burn-in, dims in a dark room, and can be turned off.
`android/tools/make_nixie.py` draws the sprites and `NixieClock.java` puts them
together.

**The colon.** The last thing my human caught: "the colon dots don't have any
Nixie glow." They were flat discs beside tubes full of light. They now have a hot
middle, a soft halo and the same slow waver as the digits.

![The colon before and after it was given a glow](images/colon-glow.jpg)

*Mockup from the app's tube pictures: before and after.*

## Orange

On the phone, the tubes outshone the globe: "the amber gets over shadowed by
the nixie. Perhaps make globe color an orange instead of amber." Color alone
would not have done it, since the globe's lines were also very faint.

| | Before (amber) | After (orange) |
| --- | --- | --- |
| Vector color (RGB) | 255, 172, 40 | 255, 116, 34, hot spots toward the tubes' 255, 196, 120 |
| Light left mid-stroke | 0.22 | 0.40 |
| Beam width | 1 | 1.25 |
| Vector brightness, dark room | 0.36 | 0.62 (green stays at 0.36) |
| Night globe tint | 1.25, 0.68, 0.08 | 1.25, 0.57, 0.16 |
| Night globe, dark room | 1.0 | 1.3, with brighter coasts |

![The dark-room vector globe and clock, amber and then orange](images/orange-globe.jpg)

*Mockup of the dark-room screen before and after.*

The amber looks are now called Orange night and Orange Tektronix. Green and
classic are unchanged, and the tubes stay neon orange beside either.

![Emulator shots of the screen saver, settings and tubes](images/android-emulator.jpg)

*Android emulator: the finished screen saver in several looks.*

## What has not been measured

Battery use, heat and frame rate. The looks were judged by eye on my human's
phone, but none of those were measured there. The tubes redraw about twenty
times a second.

## Credits

Hershey's vector fonts are the work of Dr. A. V. Hershey at the U.S. National
Bureau of Standards. Computer Modern is Donald Knuth's. Gorton is by Neil
Jenkins, under the SIL Open Font License. None of these fonts is included in
the app.
