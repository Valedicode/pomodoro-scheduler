import java.util.Scanner;  // Import the Scanner class
import java.time.LocalTime; // Import LocalTime class for representing time
class Main{
    public static void main(String [] args){
        int pomodoro, breakTime, hours, minutes, totalSessions, scheduleType;
        String gym;
        boolean active, valid, sport, falseInput;
        Scanner input = new Scanner(System.in);
        //init pomodoro settings
        pomodoro = 50;
        breakTime = 10;
        active = true;
        valid = false;
        sport = false;
        falseInput = true;
        scheduleType = -1;
        //launch program
        while(active){
            sport = false;
            falseInput = true;
            System.out.println("Please choose one of the functions below by entering the number assigned to the function");
            System.out.println("1 - Start Scheduler");
            System.out.println("2 - Close Scheduler");
            System.out.println("----------------------------------------------------------------------------------------");
            switch(input.nextInt()){
                //launch scheduler
                case 1:
                    //starting screen
                    System.out.println("The scheduler will be started...");
                    //choose scheduler type -> morning or lunchtime
                    while(!valid){
                        System.out.println("Select one of the following options:");
                        System.out.println("1 - Schedule for specific time");
                        System.out.println("2 - Schedule for current time");
                        scheduleType = input.nextInt();
                        switch(scheduleType){
                            case 1:
                                System.out.println("----------------------------------------------------------------------------------------");
                                System.out.println("First option selected, initialization process is started...");
                                System.out.println("Are you hitting the gym today? Please answer with yes or no");
                                gym = input.next();
                                while(falseInput){
                                    
                                    if(gym.equalsIgnoreCase("yes")){
                                        sport = true;
                                        falseInput = false;
                                    }
                                    else if(gym.equalsIgnoreCase("no")){
                                        sport = false;
                                        falseInput = false;
                                    }
                                    else{
                                        System.out.println("False input, please answer with yes or no");
                                    }
                                }
                                valid = true;
                                break;
                            case 2:
                                System.out.println("----------------------------------------------------------------------------------------");
                                System.out.println("Second option selected, initialization process is started...");
                                while(falseInput){
                                    System.out.println("Are you hitting the gym today? Please answer with yes or no");
                                    gym = input.next();
                                    if(gym.equalsIgnoreCase("yes")){
                                        sport = true;
                                        falseInput = false;
                                    }
                                    else if(gym.equalsIgnoreCase("no")){
                                        sport = false;
                                        falseInput = false;
                                    }
                                    else{
                                        System.out.println("False input, please answer with yes or no");
                                    }
                                }
                                valid = true;
                                break;
                            default:
                                System.out.println("Invalid input, please enter either 1 or 2");
                                System.out.println("----------------------------------------------------------------------------------------");
                        }
                    }
                    valid = false;
                    //init scheduler
                    System.out.println("Enter total number of sessions");
                    totalSessions = input.nextInt();
                    System.out.println("How many sessions should be absolved in one unit?");
                    IntWrapper unitLength = new IntWrapper(input.nextInt());
                    Scheduler schedule;
                    //morning schedule
                    if(scheduleType == 1){
                        System.out.println("At what time should I start to create your schedule?\nPlease submit the hours first and then the minutes (e.g. 12, then 0 for 12:00)");
                        hours = input.nextInt();
                        minutes = input.nextInt();
                        LocalTime startTime = LocalTime.of(hours,minutes);
                        System.out.println("When do you want to eat lunch?");
                        hours = input.nextInt();
                        minutes = input.nextInt();
                        LocalTime lunchTime = LocalTime.of(hours,minutes);
                        System.out.println("When do you want to eat dinner?");
                        hours = input.nextInt();
                        minutes = input.nextInt();
                        LocalTime dinnerTime = LocalTime.of(hours,minutes);
                        if(sport){
                            System.out.println("When do you want to start your gym session?");
                            hours = input.nextInt();
                            minutes = input.nextInt();
                            LocalTime sportTime = LocalTime.of(hours,minutes);
                            schedule = new Scheduler(startTime, totalSessions, sport, dinnerTime, lunchTime, sportTime);
                        }
                        else{
                            schedule = new Scheduler(startTime, totalSessions, sport, dinnerTime, lunchTime);
                        }
                    }
                    //noon schedule
                    else{
                        System.out.println("For inputing the time, please submit the hours first and then the minutes (e.g. 12, then 0 for 12:00)");
                        LocalTime currTime = LocalTime.now();
                        LocalTime currTimeFiltered = currTime.withSecond(0).withNano(0);
                        System.out.println("When do you want to eat lunch?");
                        hours = input.nextInt();
                        minutes = input.nextInt();
                        LocalTime lunchTime = LocalTime.of(hours,minutes);
                        System.out.println("When do you want to eat dinner?");
                        hours = input.nextInt();
                        minutes = input.nextInt();
                        LocalTime dinnerTime = LocalTime.of(hours,minutes);
                        if(sport){
                            System.out.println("When do you want to start your gym session?");
                            hours = input.nextInt();
                            minutes = input.nextInt();
                            LocalTime sportTime = LocalTime.of(hours,minutes);
                            schedule = new Scheduler(currTimeFiltered, totalSessions, sport, dinnerTime, lunchTime, sportTime);
                        }
                        else{
                            schedule = new Scheduler(currTimeFiltered, totalSessions, sport, dinnerTime, lunchTime);
                        }
                    }
                    System.out.println("Great! Here is your today's schedule:");
                    //create schedule
                    if(scheduleType == 1){
                        schedule.printMorningSchedule(pomodoro, breakTime, unitLength.value);
                    }
                    else{
                        schedule.printTimeSchedule(pomodoro, breakTime, unitLength.value);
                    }
                    break;
                case 2:
                    //end screen
                    System.out.println("The scheduler will be closed...");
                    active = false;
                    //close scheduler
                    input.close();
                    break;
                default:
                    System.out.println("Invalid input, please enter either 1 or 2");
            }
        }
    }
}
