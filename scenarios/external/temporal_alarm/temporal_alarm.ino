// Wiring code generated from an ArduinoML model
// Application name: temporalAlarm

long debounce = 200;

enum STATE {idle, lit, released};
STATE currentState = idle;
unsigned long stateEntryTime = 0;

boolean buttonBounceGuard = false;
long buttonLastDebounceTime = 0;

void setup(){
  pinMode(8, INPUT);  // button [Sensor]
  pinMode(11, OUTPUT); // led [Actuator]
  stateEntryTime = millis(); // entering the initial state
}

void loop() {
	switch(currentState){
		case idle:
			digitalWrite(11,LOW);
			buttonBounceGuard = millis() - buttonLastDebounceTime > debounce;
			if( digitalRead(8) == HIGH && buttonBounceGuard) {
				buttonLastDebounceTime = millis();
				stateEntryTime = millis();
				currentState = lit;
				break;
			}
		break;
		case lit:
			digitalWrite(11,HIGH);
			if( millis() - stateEntryTime >= 800 ) {
				stateEntryTime = millis();
				currentState = released;
				break;
			}
		break;
		case released:
			digitalWrite(11,LOW);
			buttonBounceGuard = millis() - buttonLastDebounceTime > debounce;
			if( digitalRead(8) == LOW && buttonBounceGuard) {
				buttonLastDebounceTime = millis();
				stateEntryTime = millis();
				currentState = idle;
				break;
			}
		break;
	}
}
