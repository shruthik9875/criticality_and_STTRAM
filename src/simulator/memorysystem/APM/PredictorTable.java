package memorysystem.APM;

public class PredictorTable {
	
	int table[];
	int tablesize = 12288; //12288;
	public PredictorTable()
	{
		table = new int[tablesize];
	}
	
	public void incrementCounter(long PC)
	{
		if(table[(int)(PC%tablesize)] < 3)
			table[(int)(PC%tablesize)]++;
	}
	
	public void decrementCounter(long PC)
	{
		if(table[(int)(PC%tablesize)] > 0)
			table[(int)(PC%tablesize)]--;
	}
	
	public boolean predict(long PC)
	{
		if(PC == -1)
			return false;
		else
			return (table[(int)(PC%tablesize)] >= 2);
	}

}
