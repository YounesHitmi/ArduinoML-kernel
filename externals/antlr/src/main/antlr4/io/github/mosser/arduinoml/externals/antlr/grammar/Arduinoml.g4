grammar Arduinoml;


/******************
 ** Parser rules **
 ******************/

root            :   declaration bricks states EOF;

declaration     :   'application' name=IDENTIFIER;

bricks          :   (sensor|actuator)+;
    // Configurable debounce: 'debounce 50 ms' sets the debounce delay of this sensor (200 ms when omitted).
    // As for temporal transitions, the unit is an identifier checked by the ModelBuilder.
    sensor      :   'sensor'   location (debounce='debounce' delay=NUMBER unit=IDENTIFIER)? ;
    // Exception throwing: the actuator that 'signals errors' blinks the code of the error states (at most one).
    actuator    :   'actuator' location (signals='signals' 'errors')? ;
    location    :   id=IDENTIFIER ':' port=NUMBER;

states          :   state+;
    // A state is either a normal state or an error state (same structure as the kernel: State is abstract,
    // NormalState and ErrorState are its two concrete kinds).
    state       :   normalState | errorState;
    // A normal state may have no action (outputs are kept) or no transition (a final state, reported by the validator).
    normalState :   initial? name=IDENTIFIER '{'  action* transition* '}';
    // An action drives an actuator while the system is in the state: it sets it, or makes it blink (temporal action:
    // HIGH then LOW, switched every period). Same structure as the kernel: BlinkAction is a kind of Action.
    // As for temporal transitions, the unit is an identifier checked by the ModelBuilder.
    action      :   receiver=IDENTIFIER '<=' value=SIGNAL                                   # setAction
                |   receiver=IDENTIFIER 'blinks' 'every' period=NUMBER unit=IDENTIFIER     # blinkAction
                ;
    // A transition is triggered either by sensors, or by the time spent in the state (temporal transition).
    // The unit is an identifier (checked by the ModelBuilder), so that 'ms' and 's' remain usable as names.
    // A temporal transition can have a condition, only checked during a time window that opens after the delay.
    transition  :   condition '=>' next=IDENTIFIER                              # conditionTransition
                |   'after' delay=NUMBER unit=IDENTIFIER
                    (',' condition 'within' window=NUMBER windowUnit=IDENTIFIER)?
                    '=>' next=IDENTIFIER                                        # timedTransition
                ;
    // Alternatives are listed by decreasing precedence: 'and' binds tighter than 'or'.
    condition   :   '(' condition ')'                               # parenthesizedCondition
                |   'not' condition                                 # notCondition
                |   left=condition operator='and' right=condition   # andCondition
                |   left=condition operator='or'  right=condition   # orCondition
                |   trigger=IDENTIFIER 'is' value=SIGNAL            # sensorCondition
                // Edge events: 'button pressed' holds once, when the button has just been pushed ('is' tests a level,
                // which holds as long as the button is held). The edge is an identifier (checked by the ModelBuilder:
                // pressed or released), so that 'pressed' and 'released' remain usable as names, e.g. of a state.
                |   trigger=IDENTIFIER edge=IDENTIFIER              # edgeCondition
                ;
    initial     :   '->';
    // Exception throwing: an error state blinks its error code and cannot be initial (no '->'). It is either fatal
    // or recoverable (same structure as the kernel: ErrorState is abstract, with these two concrete kinds).
    errorState  :   fatalError | recoverableError;
    // A fatal error is a sink: it can own actions (e.g. switching a buzzer off), but no transition.
    fatalError  :   'error' name=IDENTIFIER 'code' code=NUMBER ('{' action* '}')? ;
    // A recoverable error owns transitions, to recover (back to a normal state) or to get worse (to another error).
    // At least one is required, as a recoverable error without way out would be a fatal one.
    recoverableError :  'recoverable' 'error' name=IDENTIFIER 'code' code=NUMBER '{' action* transition+ '}' ;

/*****************
 ** Lexer rules **
 *****************/

// Pins and delays. Any number is accepted here: the model validator checks that the pin exists on the board
// and that the delay is positive, which gives a clearer message than a lexer error.
NUMBER          :   DIGIT+;
// Identifiers start with a lowercase letter, so that they never clash with HIGH / LOW.
IDENTIFIER      :   LOWERCASE (LOWERCASE|UPPERCASE|DIGIT|'_')*;
SIGNAL          :   'HIGH' | 'LOW';

/*************
 ** Helpers **
 *************/

fragment LOWERCASE  : [a-z];                                 // abstract rule, does not really exists
fragment UPPERCASE  : [A-Z];
fragment DIGIT      : [0-9];
NEWLINE             : ('\r'? '\n' | '\r')+      -> skip;
WS                  : ((' ' | '\t')+)           -> skip;     // who cares about whitespaces?
COMMENT             : '#' ~( '\r' | '\n' )*     -> skip;     // Single line comments, starting with a #
