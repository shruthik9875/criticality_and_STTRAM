package memorysystem.APM;

public class PredictorTable {
	
	int table[];
	
	public PredictorTable()
	{
		table = new int[12288];
	}
	
	public void incrementCounter(long PC)
	{
		if(table[(int)(PC%12288)] < 3)
			table[(int)(PC%12288)]++;
	}
	
	public void decrementCounter(long PC)
	{
		if(table[(int)(PC%12288)] > 0)
			table[(int)(PC%12288)]--;
	}
	
	public boolean predict(long PC)
	{
		if(PC == -1)
			return false;
		else
			return (table[(int)(PC%12288)] >= 2);
	}

}
