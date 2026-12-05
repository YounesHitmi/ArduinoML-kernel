// Conditional temporal transition: a push arms the system (LED on). It must be confirmed by a new push,
// made between 800 ms and 1300 ms later: the buzzer then sounds until the next push.
// A push made too early or too late does not count: after 1300 ms, the system goes back to idle.

sensor "button" pin 8
actuator "led" pin 11
actuator "buzzer" pin 12

state "idle" means led becomes low and buzzer becomes low
state "armed" means led becomes high and buzzer becomes low
state "confirmed" means led becomes low and buzzer becomes high

initial idle

from idle to armed when button becomes pressed
from armed to confirmed after 800.ms when button becomes pressed within 500.ms
from armed to idle after 1300.ms
from confirmed to idle when button becomes pressed

export "TimeWindow"
