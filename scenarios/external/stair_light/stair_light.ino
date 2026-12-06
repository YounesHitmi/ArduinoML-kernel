// Wiring code generated from an ArduinoML model
// Application name: stairLight

long debounce = 200;
long edgeDebounce = 50; // edge events: a new reading must be stable this long (ms) to be accepted

enum STATE {off, on, warning};
STATE currentState = off;
unsigned long stateEntryTime = 0;

boolean buttonBounceGuard = false;
long buttonLastDebounceTime = 0;
int buttonState = LOW; // edge events: debounced value of button
int buttonLastReading = LOW; // edge events: last raw reading
unsigned long buttonLastChange = 0; // edge events: time of the last change of the raw reading

void setup(){
  pinMode(8, INPUT);  // button [Sensor]
  buttonState = digitalRead(8);
  buttonLastReading = buttonState;
  pinMode(11, OUTPUT); // light [Actuator]
  stateEntryTime = millis(); // entering the initial state
}

void loop() {
	// edge events: debounced reading of button; buttonRising / buttonFalling hold during this iteration only
	int buttonReading = digitalRead(8);
	if (buttonReading != buttonLastReading) {
		buttonLastReading = buttonReading;
		buttonLastChange = millis();
	}
	boolean buttonRising = false;
	boolean buttonFalling = false;
	if (millis() - buttonLastChange >= edgeDebounce && buttonReading != buttonState) {
		buttonState = buttonReading;
		buttonRising = (buttonState == HIGH);
		buttonFalling = (buttonState == LOW);
	}
	switch(currentState){
		case off:
			digitalWrite(11,LOW);
			if( buttonRising) {
				stateEntryTime = millis();
				currentState = on;
				break;
			}
		break;
		case on:
			digitalWrite(11,HIGH);
			if( buttonRising) {
				stateEntryTime = millis();
				currentState = on;
				break;
			}
			if( millis() - stateEntryTime >= 10000 ) {
				stateEntryTime = millis();
				currentState = warning;
				break;
			}
		break;
		case warning:
			digitalWrite(11, (millis() - stateEntryTime) % 500 < 250 ? HIGH : LOW); // light blinks every 250 ms
			if( buttonRising) {
				stateEntryTime = millis();
				currentState = on;
				break;
			}
			if( millis() - stateEntryTime >= 3000 ) {
				stateEntryTime = millis();
				currentState = off;
				break;
			}
		break;
	}
}
