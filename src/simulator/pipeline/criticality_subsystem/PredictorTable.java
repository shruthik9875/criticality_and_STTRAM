package pipeline.criticality_subsystem;

import java.util.Random;

public class PredictorTable {

	CounterModel counterModel;
	int table[];
	int numEntries;
	int counterWidth;
	int counterThreshold;
	int maxCounterValue;
	int inc1;
	int dec1;
	int gs1;
	int cinit;
	Random randGenerator;
	
	public PredictorTable(CounterModel counterModel, int numEntries, int counterWidth, int counterThreshold, int inc1, int dec1, int gsl, int cinitial)
	{
		this.counterModel = counterModel;
		if(counterModel == CounterModel.Probabilistic)
			randGenerator = new Random();
		this.numEntries = numEntries;
		this.inc1 = inc1;
		this.dec1 = dec1;
		this.gs1=gsl;
		this.counterWidth = counterWidth;
		this.counterThreshold = counterThreshold;
		this.maxCounterValue = (int)(Math.pow(2, counterWidth) - 1);
		this.cinit = cinitial;
		table = new int[numEntries];
		for (int i = 0; i < table.length; i++)
		       table[i] = cinit;//set the initial value of counter to 10 in every table entry.
	}
	
	public void train(long PC, boolean increment)
	{
		switch(counterModel)
		{
		case Fields :
		{
			if(increment)
			{
				if(table[(int)(PC%numEntries)] < maxCounterValue-inc1)
					table[(int)(PC%numEntries)]+=inc1;
				else
					table[(int)(PC%numEntries)] = maxCounterValue;
			}
			else
			{
				if(table[(int)(PC%numEntries)] >= dec1)
					table[(int)(PC%numEntries)]-=dec1;
				else
					table[(int)(PC%numEntries)] = 0;
			}
			break;
		}
		
		case UpDown :
		{
			if(increment)
			{
				if(table[(int)(PC%numEntries)] < maxCounterValue)
					table[(int)(PC%numEntries)]++;
			}
			else
			{
				if(table[(int)(PC%numEntries)] > 0)
					table[(int)(PC%numEntries)]--;
			}
			break;
		}
		
		case Probabilistic:
		{
			int curCounterValue = table[(int)(PC%numEntries)];
			int rand = randGenerator.nextInt(1000);
			
			if(increment)
			{
				if(curCounterValue < maxCounterValue)
				{
					if(rand < 1000 * (maxCounterValue + 1 - curCounterValue)/(maxCounterValue+2))
						table[(int)(PC%numEntries)]++;
				}
			}
			else
			{
				if(curCounterValue > 0)
				{
					if(rand > 1000 * (maxCounterValue + 1 - curCounterValue)/(maxCounterValue+2))
						table[(int)(PC%numEntries)]--;
				}
			}
			break;
		}
		}
	}
	
	public int predict(long PC)
	{
		switch(counterModel)
		{
		case Fields:
		{
			if(table[(int)(PC%numEntries)] > counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case UpDown:
		{
			if(table[(int)(PC%numEntries)] > counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case Probabilistic:
		{
			return table[(int)(PC%numEntries)];
		}
		}
		
		return -1;
	}
}

