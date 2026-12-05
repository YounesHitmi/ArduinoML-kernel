// Scenario 3 with edge events: pushing the button once switches the LED on. Pushing it again switches it off.
//
// 'button becomes pressed' holds once, when the button has just been pushed: holding the button switches the LED
// only once. Compare with StateBasedAlarm.groovy, which needs two more states to wait for the release
// ('button becomes low'), because 'button becomes high' holds as long as the button is held.

sensor "button" pin 8
actuator "led" pin 11

state "off" means led becomes low
state "on" means led becomes high

initial off

from off to on when button becomes pressed
from on to off when button becomes pressed

export "StateBasedAlarmEdges"
