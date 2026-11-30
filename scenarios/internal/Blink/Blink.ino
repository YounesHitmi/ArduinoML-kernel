// Wiring code generated from an ArduinoML model
// Application name: Blink

long debounce = 200;

enum STATE {lightOn, lightOff};
STATE currentState = lightOn;
unsigned long stateEntryTime = 0;

void setup(){
  pinMode(12, OUTPUT); // led [Actuator]
  stateEntryTime = millis(); // entering the initial state
}

void loop() {
	switch(currentState){
		case lightOn:
			digitalWrite(12,HIGH);
			if( millis() - stateEntryTime >= 500 ) {
				stateEntryTime = millis();
				currentState = lightOff;
				break;
			}
		break;
		case lightOff:
			digitalWrite(12,LOW);
			if( millis() - stateEntryTime >= 1000 ) {
				stateEntryTime = millis();
				currentState = lightOn;
				break;
			}
		break;
	}
}
