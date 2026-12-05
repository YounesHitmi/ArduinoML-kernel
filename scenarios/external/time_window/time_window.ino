// Wiring code generated from an ArduinoML model
// Application name: timeWindow

long debounce = 200;
long edgeDebounce = 50; // edge events: a new reading must be stable this long (ms) to be accepted

enum STATE {idle, armed, confirmed};
STATE currentState = idle;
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
  pinMode(11, OUTPUT); // led [Actuator]
  pinMode(12, OUTPUT); // buzzer [Actuator]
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
		case idle:
			digitalWrite(11,LOW);
			digitalWrite(12,LOW);
			if( buttonRising) {
				stateEntryTime = millis();
				currentState = armed;
				break;
			}
		break;
		case armed:
			digitalWrite(11,HIGH);
			digitalWrite(12,LOW);
			if( millis() - stateEntryTime >= 800 && millis() - stateEntryTime < 1300 && buttonRising ) {
				stateEntryTime = millis();
				currentState = confirmed;
				break;
			}
			if( millis() - stateEntryTime >= 1300 ) {
				stateEntryTime = millis();
				currentState = idle;
				break;
			}
		break;
		case confirmed:
			digitalWrite(11,LOW);
			digitalWrite(12,HIGH);
			if( buttonRising) {
				stateEntryTime = millis();
				currentState = idle;
				break;
			}
		break;
	}
}
