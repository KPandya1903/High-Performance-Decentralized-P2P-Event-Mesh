# AWS EC2 Deployment Guide

This guide walks through deploying a multi-node DHT Event Mesh on Amazon EC2 instances.

## Prerequisites

- AWS Account with EC2 access
- AWS CLI configured
- SSH key pair created in AWS

## EC2 Instance Setup

### 1. Launch EC2 Instances

Launch at least 3 EC2 instances for a meaningful demonstration:

**Recommended Instance Type**: `t3.small` or `t3.medium`
- 2 vCPUs
- 2-4 GB RAM
- Sufficient for handling concurrent gRPC connections

**AMI**: Amazon Linux 2023 or Ubuntu 22.04 LTS

**Instance Configuration**:
```bash
# Using AWS CLI to launch instances
aws ec2 run-instances \
  --image-id ami-0123456789abcdef0 \
  --count 3 \
  --instance-type t3.small \
  --key-name your-key-pair \
  --security-group-ids sg-0123456789abcdef0 \
  --subnet-id subnet-0123456789abcdef0 \
  --tag-specifications 'ResourceType=instance,Tags=[{Key=Name,Value=dht-node-1}]'
```

### 2. Configure Security Groups

Create a security group with the following rules:

**Inbound Rules**:
```
Type            Protocol    Port Range    Source          Description
SSH             TCP         22            Your IP/0.0.0.0/0  SSH access
Custom TCP      TCP         5001-5010     sg-xxxxxxxx        DHT gRPC ports (from same SG)
Custom TCP      TCP         5001-5010     Your IP             Testing from your machine
```

**Outbound Rules**:
```
Type            Protocol    Port Range    Destination     Description
All Traffic     All         All           0.0.0.0/0       Allow all outbound
```

**AWS CLI Example**:
```bash
# Create security group
aws ec2 create-security-group \
  --group-name dht-event-mesh-sg \
  --description "Security group for DHT Event Mesh nodes" \
  --vpc-id vpc-0123456789abcdef0

# Add SSH access (replace with your IP)
aws ec2 authorize-security-group-ingress \
  --group-id sg-0123456789abcdef0 \
  --protocol tcp \
  --port 22 \
  --cidr 0.0.0.0/0

# Add gRPC ports from same security group
aws ec2 authorize-security-group-ingress \
  --group-id sg-0123456789abcdef0 \
  --protocol tcp \
  --port 5001-5010 \
  --source-group sg-0123456789abcdef0

# Add gRPC ports from your IP (for testing)
aws ec2 authorize-security-group-ingress \
  --group-id sg-0123456789abcdef0 \
  --protocol tcp \
  --port 5001-5010 \
  --cidr YOUR_IP/32
```

## Software Installation

### 3. Install Java on Each Instance

SSH into each instance and install Java 17:

**Amazon Linux 2023**:
```bash
sudo yum update -y
sudo yum install java-17-amazon-corretto-devel -y
java -version
```

**Ubuntu 22.04**:
```bash
sudo apt update
sudo apt install openjdk-17-jdk -y
java -version
```

### 4. Install Maven (Build Machine Only)

On your local machine or a build instance:

```bash
# Amazon Linux 2023
sudo yum install maven -y

# Ubuntu 22.04
sudo apt install maven -y

mvn -version
```

## Application Deployment

### 5. Build the Application

On your local machine:

```bash
cd /path/to/High-Performance\ Decentralized\ P2P\ Event\ Mesh
mvn clean package

# This creates: target/p2p-event-mesh-1.0-SNAPSHOT.jar
```

### 6. Transfer JAR to EC2 Instances

Get your EC2 instance private IP addresses:
```bash
aws ec2 describe-instances \
  --filters "Name=tag:Name,Values=dht-node-*" \
  --query "Reservations[].Instances[].[InstanceId,PrivateIpAddress,PublicIpAddress]" \
  --output table
```

Example output:
```
Node 1: Private IP: 10.0.1.10, Public IP: 54.123.45.67
Node 2: Private IP: 10.0.1.11, Public IP: 54.123.45.68
Node 3: Private IP: 10.0.1.12, Public IP: 54.123.45.69
```

Transfer JAR to each instance:
```bash
# Transfer to Node 1
scp -i your-key.pem target/p2p-event-mesh-1.0-SNAPSHOT.jar \
  ec2-user@54.123.45.67:/home/ec2-user/

# Transfer to Node 2
scp -i your-key.pem target/p2p-event-mesh-1.0-SNAPSHOT.jar \
  ec2-user@54.123.45.68:/home/ec2-user/

# Transfer to Node 3
scp -i your-key.pem target/p2p-event-mesh-1.0-SNAPSHOT.jar \
  ec2-user@54.123.45.69:/home/ec2-user/
```

## Running the DHT Network

### 7. Start Node 1 (Bootstrap Node)

SSH into Node 1:
```bash
ssh -i your-key.pem ec2-user@54.123.45.67
```

Start the bootstrap node using **private IP**:
```bash
java -jar p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.10:5001
```

Leave this terminal open to interact with the CLI.

### 8. Start Node 2

In a new terminal, SSH into Node 2:
```bash
ssh -i your-key.pem ec2-user@54.123.45.68
```

Join the ring via Node 1:
```bash
java -jar p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.11:5001 10.0.1.10:5001
```

### 9. Start Node 3

In another terminal, SSH into Node 3:
```bash
ssh -i your-key.pem ec2-user@54.123.45.69
```

Join the ring via Node 1:
```bash
java -jar p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.12:5001 10.0.1.10:5001
```

## Verification and Testing

### 10. Verify Ring Formation

On each node, run:
```bash
> info
> routes
```

You should see:
- Each node has a different Node ID
- Finger tables point to other nodes
- Predecessors are set correctly

### 11. Test DHT Functionality

**On Node 1**:
```bash
> addBinding user:alice alice@example.com
> addBinding user:bob bob@example.com
> addBinding sensor:temp 72.5
```

**On Node 2**:
```bash
> get user:alice
> storage
```

**On Node 3**:
```bash
> get sensor:temp
> storage
```

Keys should be distributed across nodes based on consistent hashing.

### 12. Test Event Streaming

**On Node 1** - Subscribe to events:
```bash
> listenOn order:12345
Listener established for key 'order:12345'
```

**On Node 2** - Trigger event:
```bash
> addBinding order:12345 pending
```

**Node 1 should receive**:
```
[EVENT] New binding for key 'order:12345':
  Value: pending
  Stored at: 10.0.1.12:5001 (id: 7a8b9c...)
```

### 13. Test Node Failure Recovery

**Kill Node 3**:
```bash
# In Node 3 terminal
> exit
```

**On Node 1 and 2**:
```bash
> routes
> info
```

After stabilization (10-15 seconds), the finger tables should update and exclude the failed node.

**Restart Node 3**:
```bash
java -jar p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.12:5001 10.0.1.10:5001
```

The network should re-integrate Node 3 automatically.

## Running as a Background Service

### 14. Create systemd Service (Optional)

On each node, create `/etc/systemd/system/dht-node.service`:

**Node 1**:
```ini
[Unit]
Description=DHT Event Mesh Node
After=network.target

[Service]
Type=simple
User=ec2-user
WorkingDirectory=/home/ec2-user
ExecStart=/usr/bin/java -jar /home/ec2-user/p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.10:5001
Restart=on-failure
RestartSec=10

[Install]
WantedBy=multi-user.target
```

**Node 2**:
```ini
ExecStart=/usr/bin/java -jar /home/ec2-user/p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.11:5001 10.0.1.10:5001
```

**Node 3**:
```ini
ExecStart=/usr/bin/java -jar /home/ec2-user/p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.12:5001 10.0.1.10:5001
```

Enable and start services:
```bash
sudo systemctl daemon-reload
sudo systemctl enable dht-node
sudo systemctl start dht-node
sudo systemctl status dht-node
```

View logs:
```bash
sudo journalctl -u dht-node -f
```

## Performance Testing

### 15. Load Testing

From your local machine:

```bash
# Test throughput
for i in {1..1000}; do
  echo "addBinding key$i value$i" | \
  java -jar target/p2p-event-mesh-1.0-SNAPSHOT.jar 10.0.1.10:5001 &
done
```

Monitor on nodes:
```bash
> storage
> info
```

### 16. Network Latency Testing

Measure lookup latency:
```bash
# On Node 1
time > get key500
```

Expected latency: < 100ms for 3-node network

## Monitoring and Troubleshooting

### Check Network Connectivity

```bash
# Test gRPC connectivity from Node 2 to Node 1
telnet 10.0.1.10 5001

# Test with grpcurl (if installed)
grpcurl -plaintext 10.0.1.10:5001 list
```

### View Application Logs

The application uses SLF4J with Logback. Check console output or configure file logging in `src/main/resources/logback.xml`.

### Common Issues

1. **"Connection refused"**: Check security group rules and private IPs
2. **"Node not joining ring"**: Verify bootstrap node is running first
3. **"Events not received"**: Ensure listener is on the correct responsible node

## Cleanup

### Terminate Instances

```bash
aws ec2 terminate-instances \
  --instance-ids i-0123456789abcdef0 i-0123456789abcdef1 i-0123456789abcdef2
```

### Delete Security Group

```bash
aws ec2 delete-security-group --group-id sg-0123456789abcdef0
```

## Cost Estimation

**Hourly Cost (US East)**:
- 3x t3.small instances: ~$0.063/hour
- Data transfer: Minimal for testing

**Monthly Cost**: ~$45 if running 24/7

**Recommendation**: Stop instances when not in use to minimize costs.

## Architecture Diagram

```
┌─────────────────────────────────────────────────────┐
│                   VPC (10.0.0.0/16)                 │
│                                                     │
│  ┌──────────────────────────────────────────────┐  │
│  │         Public Subnet (10.0.1.0/24)          │  │
│  │                                              │  │
│  │  ┌──────────┐    ┌──────────┐   ┌────────┐ │  │
│  │  │  Node 1  │───>│  Node 2  │<─>│ Node 3 │ │  │
│  │  │10.0.1.10 │    │10.0.1.11 │   │10.0.1.12│ │  │
│  │  │  :5001   │    │  :5001   │   │  :5001  │ │  │
│  │  └────┬─────┘    └────┬─────┘   └────┬───┘ │  │
│  │       │               │              │      │  │
│  └───────┼───────────────┼──────────────┼──────┘  │
│          │               │              │         │
│     ┌────▼───────────────▼──────────────▼────┐    │
│     │      Security Group (ports 22, 5001)   │    │
│     └────────────────────────────────────────┘    │
│                                                    │
└────────────────────────────────────────────────────┘
                        │
                        │ Internet Gateway
                        ▼
                  Your Machine
```

## Next Steps

- Configure CloudWatch monitoring for metrics
- Set up Application Load Balancer for client connections
- Implement data persistence with Amazon EBS
- Add TLS encryption for production use
- Integrate with AWS Lambda for event processing

## Resume Highlights

When documenting this project on your resume:

- **Scalability**: Deployed distributed hash table across multiple AWS EC2 instances with O(log N) lookup complexity
- **Fault Tolerance**: Implemented self-healing Chord protocol with automatic stabilization and node failure detection
- **Real-Time Processing**: Built event mesh with gRPC server-side streaming for sub-millisecond event propagation
- **Cloud Infrastructure**: Configured AWS security groups, VPC networking, and automated deployment scripts
- **Performance**: Achieved consistent hashing-based load distribution with concurrent request handling using Java locks
