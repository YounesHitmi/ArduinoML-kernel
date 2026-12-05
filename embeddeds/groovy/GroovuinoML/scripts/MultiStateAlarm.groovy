// Pushing the button starts the buzzer. Pushing it again stops the buzzer and switches the LED on.
// Pushing it again switches the LED off, and the system is ready to buzz again after one push, and so on.
//
// As in the state-based alarm, a push is a press followed by a release: each step has a second state
// that waits for the button to be released, so that holding the button does not run through the cycle.
// Every state sets both actuators, so that each one reads as a line of the table of outputs.

sensor "button" pin 8
actuator "led" pin 11
actuator "buzzer" pin 12

state "ready" means buzzer becomes low and led becomes low
// the buzzer is on, waiting for the button to be released
state "startBuzzing" means buzzer becomes high and led becomes low
state "buzzing" means buzzer becomes high and led becomes low
// the LED is on, waiting for the button to be released
state "startLighting" means buzzer becomes low and led becomes high
state "lighting" means buzzer becomes low and led becomes high
// everything is off, waiting for the button to be released
state "resetting" means buzzer becomes low and led becomes low

initial ready

from ready to startBuzzing when button becomes high
from startBuzzing to buzzing when button becomes low
from buzzing to startLighting when button becomes high
from startLighting to lighting when button becomes low
from lighting to resetting when button becomes high
from resetting to ready when button becomes low

export "MultiStateAlarm"
